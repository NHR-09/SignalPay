package `in`.offlineguide.signalpay

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private fun rejected(block: () -> Unit) = assertThrows(IllegalArgumentException::class.java, block)
    private val merchant get() = PaymentCore.parse(
        "upi://pay?pa=shop%40bank&pn=Tea+%26+Co&am=123.40&mc=5812", true)

    @Test fun fixedMerchantRoundTrip() {
        assertEquals(Kind.MERCHANT, merchant.kind)
        assertEquals(12340, merchant.fixed)
        val uri = PaymentCore.payment(Transfer(merchant, 12340, Kind.MERCHANT))
        assertEquals("upi://pay?pa=shop%40bank&pn=Tea%20%26%20Co&mc=5812&cu=INR&am=123.40", uri)
        assertEquals(merchant, PaymentCore.parse(uri, true))
        rejected { Transfer(merchant, 100, Kind.MERCHANT) }
        rejected { Transfer(merchant, 12340, Kind.PERSON) }
    }

    @Test fun personalQR() {
        val name = "Anita + कुमार"
        val uri = PaymentCore.receive("anita@bank", name, "0.01")
        assertEquals(Payee("anita@bank", name, fixed = 1), PaymentCore.parse(uri, true))
        assertNull(PaymentCore.parse(PaymentCore.receive("a@bank", "A", ""), true).fixed)
        assertEquals("user@bank", PaymentCore.parse("user@bank").id)
        rejected { PaymentCore.receive("a@example", "A", "1") }
    }

    @Test fun noNumberInference() {
        val personal = PaymentCore.mobile("+91 90000 00001")
        assertEquals("9000000001", personal.id)
        rejected { PaymentCore.payment(Transfer(personal, 10, Kind.PERSON)) }
        assertFalse(PaymentCore.parse("9000000001@bank").mobile)
        rejected { PaymentCore.mobile("9000000001,1234") }
    }

    @Test fun amountAndUnicodeValidationCrossJni() {
        for (n in listOf(1, 10, 123, 1000, 500000)) assertEquals(n, PaymentCore.paise(rupees(n)))
        for (s in listOf("0", "-1", "1.234", "5000.01", "1e2")) {
            val error = rejected { PaymentCore.paise(s) }
            assertTrue(error.message!!.contains("₹"))
        }
        for (s in listOf("upi://pay?pa=x@bank&am=1&AM=2", "upi://pay?pa=x@bank&tr=order",
                "upi://pay?pa=x@bank&pn=%0A", "upi://pay?pa=x@bank&pn=%FF",
                "upi://pay?pa=y@example", "x@bank", "tel:*99#")) {
            rejected { PaymentCore.parse(s, true) }
        }
    }

    @Test fun signalAndChannelChecks() {
        val all = Connection(true, Service.AVAILABLE)
        val wifi = Connection(true, Service.NONE)
        val offline = Connection(false, Service.NONE)
        val unsure = Connection(false, Service.UNKNOWN)
        assertEquals(listOf(Route.UPI, Route.MENU), all.options(merchant, null, false))
        assertEquals(listOf(Route.UPI), wifi.options(merchant, null, false))
        assertTrue(offline.options(merchant, null, true).isEmpty())
        assertTrue(unsure.options(merchant, null, false).isEmpty())
        assertEquals(listOf(Route.MENU), unsure.options(merchant, null, true))
        assertEquals(listOf(Route.MENU, Route.VOICE), unsure.options(PaymentCore.mobile("9000000001"), null, true))
        assertEquals(listOf(Route.VOICE), all.options(null, Route.VOICE, false))
        assertTrue(wifi.options(null, Route.MENU, true).isEmpty())
        assertTrue(all.options(merchant, Route.VOICE, true).isEmpty())
        assertEquals(listOf(Route.VOICE), all.options(PaymentCore.mobile("9000000001"), Route.VOICE, false))
    }

    @Test fun phoneTargetsAreFixed() {
        assertEquals("*99#", BankService.forRoute(Route.MENU).number)
        assertEquals("*99*1#", BankService.forRoute(Route.MENU, true).number)
        assertEquals("9188123123", BankService.forRoute(Route.VOICE).number)
        rejected { BankService.forRoute(Route.UPI) }
    }
}
