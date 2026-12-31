package `in`.offlineguide.signalpay

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class AddressAndQrTest {
    private val uri = "upi://pay?pa=anita%40bank&pn=Anita&cu=INR&am=50"
    @Test fun oneAddressOneTap() {
        val offer = AddressExchange(uri, 100)
        assertNull(offer.answer(byteArrayOf(0, 1), 110))
        val data = checkNotNull(offer.answer(AddressExchange.SELECT, 111))
        assertEquals(uri, AddressExchange.parse(data))
        assertEquals(5000, PaymentCore.parse(AddressExchange.parse(data), true).fixed)
        assertNull(offer.answer(AddressExchange.SELECT, 112))
    }

    @Test fun addressTimeout() {
        assertNull(AddressExchange(uri, 500).answer(AddressExchange.SELECT, 30500))
    }

    @Test fun rejectMalformedOrOversizedMessages() {
        for (payload in listOf("tel:*99#", uri + "a".repeat(241), "$uri\n")) {
            assertThrows(IllegalArgumentException::class.java) { AddressExchange(payload, 0) }
        }
        for (payload in listOf(byteArrayOf(), byteArrayOf(0x6a,0x82.toByte()), byteArrayOf(0,0x90.toByte(),0))) {
            assertThrows(IOException::class.java) { AddressExchange.parse(payload) }
        }
    }

    private fun pixels(text: String, size: Int): ByteArray {
        val matrix = Qr.encode(text)
        return Qr.luminance(size, size) { row, y ->
            for (x in row.indices) {
                row[x] = if (matrix[x * matrix.width / size, y * matrix.height / size]) 0xff112f2a.toInt() else -1
            }
        }
    }
    @Test fun readsInvertedImages() {
        val size = 420
        val a = pixels(uri, size)
        assertEquals(uri, Qr.decode(size, size, a))
        val b = ByteArray(a.size) { a[it].toInt().inv().toByte() }
        assertEquals(uri, Qr.decode(size, size, b))
    }
    @Test fun blankAndAmbiguousImagesRejected() {
        val size = 420
        val a = pixels(uri, size)
        val b = pixels(uri.replace("anita", "other"), size)
        val image = ByteArray(2 * a.size)
        repeat(size) { y ->
            a.copyInto(image, 2 * size * y, size * y, size * (y + 1))
            b.copyInto(image, 2 * size * y + size, size * y, size * (y + 1))
        }
        assertThrows(IOException::class.java) { Qr.decode(size * 2, size, image) }
        assertThrows(IOException::class.java) { Qr.decode(size, size, ByteArray(size * size)) }
        assertThrows(IOException::class.java) { Qr.luminance(1801, 1801) { _, _ -> } }
    }
}
