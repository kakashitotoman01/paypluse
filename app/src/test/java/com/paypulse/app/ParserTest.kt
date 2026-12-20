package com.paypulse.app

import org.junit.Assert.*
import org.junit.Test

class ParserTest {
    private val GPAY = "com.google.android.apps.nbu.paisa.user"
    private val SMS = "com.google.android.apps.messaging"

    @Test fun gpaySent() {
        val p = Parser.parse(GPAY, "Google Pay", "Paid ₹250 to Ravi Kumar. UPI Ref No 412345678901", 0)!!
        assertEquals(25000L, p.amountPaise); assertEquals("SENT", p.type); assertEquals("SUCCESS", p.status)
        assertEquals("Google Pay", p.app); assertEquals("Ravi Kumar", p.merchant); assertEquals("412345678901", p.ref)
    }
    @Test fun bankSmsDebit() {
        val p = Parser.parse(SMS, "VM-SBIUPI", "Dear SBI User, Rs.1,500.00 debited from A/c XX1234 on 20-12-26 to VPA ravi@oksbi (UPI Ref No 412345678902)", 0)!!
        assertEquals(150000L, p.amountPaise); assertEquals("SENT", p.type); assertEquals("SBI", p.app)
        assertEquals("ravi@oksbi", p.merchant); assertEquals("412345678902", p.ref)
    }
    @Test fun received() {
        val p = Parser.parse("com.phonepe.app", "PhonePe", "Received ₹800 from Anita", 0)!!
        assertEquals("RECEIVED", p.type); assertEquals("PhonePe", p.app)
    }
    @Test fun failedIsNotSuccess() {
        val p = Parser.parse("net.one97.paytm", "Paytm", "Payment of ₹100 to Shop failed", 0)!!
        assertEquals("FAILED", p.status); assertEquals("Shop", p.merchant)
    }
    @Test fun ignoresPromoOtpAndUnknownApps() {
        assertNull(Parser.parse(GPAY, "Google Pay", "Get cashback up to ₹100 on your next payment! Offer ends soon", 0))
        assertNull(Parser.parse(SMS, "Bank", "Your OTP is 482913. Do not share. Txn of Rs 500", 0))
        assertNull(Parser.parse("com.whatsapp", "Ravi", "I sent you ₹500", 0))
    }
    @Test fun dedup() {
        val a = Key("Google Pay", null, 1_000_000, 25000, "SENT")
        assertTrue(Dedup.isDuplicate(a, Key("SBI", null, 1_060_000, 25000, "SENT")))      // app + bank SMS
        assertFalse(Dedup.isDuplicate(a, Key("Google Pay", null, 1_060_000, 25000, "SENT"))) // two real payments
        assertFalse(Dedup.isDuplicate(a, Key("SBI", null, 9_000_000, 25000, "SENT")))     // too far apart
        assertTrue(Dedup.isDuplicate(a.copy(refHash = "x"), Key("SBI", "x", 9_000_000, 99, "SENT"))) // same ref
        assertFalse(Dedup.isDuplicate(a.copy(refHash = "x"), Key("SBI", "y", 1_000_000, 25000, "SENT")))
    }
}
