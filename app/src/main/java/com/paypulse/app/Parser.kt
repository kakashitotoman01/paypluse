package com.paypulse.app

import java.math.BigDecimal

/** Turns one notification into a transaction, or null if it is not a payment alert. Pure Kotlin. */
object Parser {
    data class Parsed(
        val amountPaise: Long, val app: String, val type: String, val status: String,
        val merchant: String?, val ref: String?, val time: Long
    )

    private val PAY = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.amazon.mShop.android.shopping" to "Amazon Pay"
    )
    private val MSG = setOf(
        "com.google.android.apps.messaging", "com.samsung.android.messaging",
        "com.android.mms", "com.android.messaging"
    )
    private const val GMAIL = "com.google.android.gm"
    private val BANK_PKG = Regex("bank|sbi|hdfc|icici|axis|kotak|canara|pnb|yono|imobile|idfc")
    private val BANKS = listOf(
        "SBI" to "\\bsbi\\b", "HDFC Bank" to "\\bhdfc\\b", "ICICI Bank" to "\\bicici\\b",
        "Axis Bank" to "\\baxis\\b", "Kotak" to "\\bkotak\\b", "Canara Bank" to "\\bcanara\\b",
        "PNB" to "\\bpnb\\b", "Bank of Baroda" to "\\b(bob|bank of baroda)\\b",
        "Indian Bank" to "\\bindian bank\\b", "IOB" to "\\biob\\b", "Union Bank" to "\\bunion bank\\b",
        "IDFC First" to "\\bidfc\\b", "Yes Bank" to "\\byes bank\\b"
    ).map { it.first to Regex(it.second, RegexOption.IGNORE_CASE) }

    private val AMOUNT = Regex("""(?:₹|\b(?:rs\.?|inr))\s?([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val RECV = Regex("""\b(credited|received|deposited|refund(?:ed)?|paid you|sent you)\b""")
    private val SENT = Regex("""\b(debited|paid|sent|spent|withdrawn|transferred)\b""")
    private val FAIL = Regex("""\b(fail(?:ed|ure)?|declined|unsuccessful|not completed|reversed|could not)\b""")
    private val PEND = Regex("""\b(pending|processing|in progress|awaiting|initiated)\b""")
    private val OK = Regex("""\b(success(?:ful(?:ly)?)?|debited|credited|received|paid|sent|completed|deposited)\b""")
    private val TXNWORD = Regex("""\b(payment|transaction|txn)\b""")
    private val PROMO = Regex("""\b(offer|cashback|reward|coupon|discount|win|avail|get up to|apply now|limited time|loan)\b""")
    private val REAL = Regex("""\b(debited|credited|successful|ref|utr|txn)\b""")
    private val OTP = Regex("""\botp\b|one.time password""")
    private val MERCHANT = Regex(
        """\b(?:to|from|at)\s+([A-Za-z0-9][A-Za-z0-9 .&'@_-]{1,30}?)(?=\s+(?:on|via|using|ref|upi|a/c|from|\d{1,2}[-/])|[.,;(]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val REF = Regex(
        """(?:ref(?:erence)?(?:\s*(?:no|id|number))?|txn\s*(?:id|no)|utr)\.?\s*[:#-]?\s*((?=[A-Za-z0-9]*\d)[A-Za-z0-9]{9,})""",
        RegexOption.IGNORE_CASE
    )

    fun parse(pkg: String, title: String, text: String, time: Long): Parsed? {
        val relevant = pkg in PAY || pkg in MSG || pkg == GMAIL || BANK_PKG.containsMatchIn(pkg.lowercase())
        if (!relevant || (title.isBlank() && text.isBlank())) return null
        val body = "$title. $text"
        val lower = body.lowercase()
        if (OTP.containsMatchIn(lower) && !Regex("""debited|credited""").containsMatchIn(lower)) return null
        if (PROMO.containsMatchIn(lower) && !REAL.containsMatchIn(lower)) return null

        val amt = AMOUNT.find(body)?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull() ?: return null
        val paise = amt.multiply(BigDecimal(100)).toLong()
        if (paise <= 0) return null

        val fail = FAIL.containsMatchIn(lower)
        val pend = PEND.containsMatchIn(lower)
        val type = when {
            RECV.containsMatchIn(lower) -> "RECEIVED"
            SENT.containsMatchIn(lower) -> "SENT"
            (fail || pend) && TXNWORD.containsMatchIn(lower) -> "SENT"
            else -> return null
        }
        val status = when {
            fail -> "FAILED"
            pend -> "PENDING"
            OK.containsMatchIn(lower) -> "SUCCESS"
            else -> "UNKNOWN"
        }
        val app = PAY[pkg] ?: BANKS.firstOrNull { it.second.containsMatchIn(body) }?.first ?: when {
            pkg == GMAIL -> "Email"
            pkg in MSG -> "Bank SMS"
            else -> title.take(24).ifBlank { pkg }
        }
        val merchant = MERCHANT.find(body)?.groupValues?.get(1)?.trim()
            ?.replace(Regex("^VPA\\s+", RegexOption.IGNORE_CASE), "")
            ?.replace(Regex("\\s+(failed|declined|pending|successful|unsuccessful)$", RegexOption.IGNORE_CASE), "")
            ?.takeUnless { it.lowercase().startsWith("your ") || it.contains("a/c", true) }
        val ref = REF.find(body)?.groupValues?.get(1)
        return Parsed(paise, app, type, status, merchant, ref, time)
    }
}
