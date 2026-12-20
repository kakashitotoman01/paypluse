package com.paypulse.app

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

@Entity(tableName = "txn", indices = [Index("refHash"), Index("time")])
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long, val time: Long, val app: String,
    val type: String, val status: String,
    val merchantEnc: String?, val refEnc: String?, val refHash: String?,
    val sources: Int = 1
) { fun key() = Key(app, refHash, time, amountPaise, type) }

@Dao
interface TxnDao {
    @Query("SELECT * FROM txn ORDER BY time DESC") fun all(): Flow<List<Txn>>
    @Query("SELECT * FROM txn WHERE time >= :from ORDER BY time DESC") suspend fun since(from: Long): List<Txn>
    @Query("SELECT * FROM txn WHERE refHash = :h LIMIT 1") suspend fun byRef(h: String): Txn?
    @Query("SELECT * FROM txn WHERE amountPaise = :a AND type = :t AND time BETWEEN :from AND :to")
    suspend fun candidates(a: Long, t: String, from: Long, to: Long): List<Txn>
    @Insert suspend fun insert(t: Txn): Long
    @Update suspend fun update(t: Txn)
    @Query("DELETE FROM txn") suspend fun clear()
}

@Database(entities = [Txn::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): TxnDao
    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "paypulse.db").build().also { inst = it }
        }
    }
}

object Repo {
    private fun rank(s: String) = when (s) { "SUCCESS", "FAILED" -> 2; "PENDING" -> 1; else -> 0 }

    /** Returns true if a new row was created, false if merged into an existing one. */
    suspend fun add(ctx: Context, p: Parser.Parsed): Boolean {
        val dao = AppDb.get(ctx).dao()
        val rh = p.ref?.let { Crypto.hash(it) }
        val pk = Key(p.app, rh, p.time, p.amountPaise, p.type)
        val old = rh?.let { dao.byRef(it) }
            ?: dao.candidates(p.amountPaise, p.type, p.time - Dedup.WINDOW, p.time + Dedup.WINDOW)
                .firstOrNull { Dedup.isDuplicate(it.key(), pk) }
        if (old == null) {
            dao.insert(Txn(amountPaise = p.amountPaise, time = p.time, app = p.app, type = p.type, status = p.status,
                merchantEnc = Crypto.enc(p.merchant), refEnc = Crypto.enc(p.ref), refHash = rh))
            return true
        }
        dao.update(old.copy(
            status = if (rank(p.status) >= rank(old.status)) p.status else old.status,
            merchantEnc = old.merchantEnc ?: Crypto.enc(p.merchant),
            refEnc = old.refEnc ?: Crypto.enc(p.ref),
            refHash = old.refHash ?: rh,
            sources = old.sources + 1
        ))
        return false
    }
}

object Calc {
    /** Only SUCCESS transactions count toward money totals. */
    data class Sum(val recv: Long, val sent: Long, val ok: Int, val failed: Int, val pending: Int) {
        val net get() = recv - sent
    }

    fun sum(l: List<Txn>) = Sum(
        l.filter { it.status == "SUCCESS" && it.type == "RECEIVED" }.sumOf { it.amountPaise },
        l.filter { it.status == "SUCCESS" && it.type == "SENT" }.sumOf { it.amountPaise },
        l.count { it.status == "SUCCESS" }, l.count { it.status == "FAILED" }, l.count { it.status == "PENDING" }
    )

    /** 0 = today, 1 = last 7 days, 2 = this calendar month. */
    fun start(period: Int): Long {
        val z = ZoneId.systemDefault(); val t = LocalDate.now(z)
        val d = when (period) { 0 -> t; 1 -> t.minusDays(6); else -> t.withDayOfMonth(1) }
        return d.atStartOfDay(z).toInstant().toEpochMilli()
    }
}
