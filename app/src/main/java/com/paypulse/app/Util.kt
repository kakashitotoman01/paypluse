package com.paypulse.app

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/** Identity fields used for duplicate matching (no Android/Room deps, so it is unit-testable). */
data class Key(val app: String, val refHash: String?, val time: Long, val amountPaise: Long, val type: String)

object Dedup {
    const val WINDOW = 5 * 60_000L

    /** Same reference ID => same payment. Otherwise: same amount+type, from a DIFFERENT source, within 5 minutes. */
    fun isDuplicate(a: Key, b: Key): Boolean {
        if (a.refHash != null && b.refHash != null) return a.refHash == b.refHash
        return a.app != b.app && a.amountPaise == b.amountPaise && a.type == b.type &&
            abs(a.time - b.time) <= WINDOW
    }
}

fun inr(paise: Long): String {
    val nf = NumberFormat.getNumberInstance(Locale("en", "IN"))
    nf.minimumFractionDigits = if (paise % 100 == 0L) 0 else 2
    nf.maximumFractionDigits = 2
    return "₹" + nf.format(paise / 100.0)
}
