package com.paypulse.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** The single consolidated "PayPulse – Today" notification, updated in place. */
object Summary {
    private const val CH = "paypulse_summary"
    private const val ID = 1
    val hm: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm a")

    suspend fun refresh(ctx: Context) {
        val list = AppDb.get(ctx).dao().since(Calc.start(0))
        if (list.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Payment summary", NotificationManager.IMPORTANCE_DEFAULT))
        val s = Calc.sum(list)
        val net = (if (s.net >= 0) "+" else "-") + inr(abs(s.net))
        val head = "In ${inr(s.recv)} · Out ${inr(s.sent)} · Net $net"
        val lines = list.take(8).joinToString("\n") {
            val t = Instant.ofEpochMilli(it.time).atZone(ZoneId.systemDefault()).format(hm)
            val sign = if (it.type == "RECEIVED") "+" else "-"
            val st = if (it.status != "SUCCESS") "  [${it.status.lowercase()}]" else ""
            "$t  ${it.app}  $sign${inr(it.amountPaise)}$st"
        }
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("PayPulse – Today")
            .setContentText(head)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$head\n\n$lines"))
            .setContentIntent(open).build()
        NotificationManagerCompat.from(ctx).notify(ID, n)
    }

    fun cancel(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID)
}
