package `in`.offlineguide.signalpay

import android.app.Activity
import android.content.pm.PackageManager
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.cardemulation.HostApduService
import android.nfc.tech.IsoDep
import android.nfc.tech.Ndef
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.IOException

// Private non-payment application ID. The response only contains a UPI address.
class AddressExchange(payload: String, now: Long) {
    private val data = payload.toByteArray(Charsets.US_ASCII)
    private val deadline = now + 30_000
    private var used = false
    init {
        require(data.size <= 240 && payload.startsWith("upi://pay?pa=") && payload.all { it.code in 33..126 }) {
            "This address is too long for NFC. Show the QR instead."
        }
    }

    @Synchronized fun answer(command: ByteArray?, now: Long): ByteArray? {
        if (used || now >= deadline || !SELECT.contentEquals(command)) return null
        used = true
        return data + byteArrayOf(0x90.toByte(), 0)
    }

    companion object {
        val SELECT get() = byteArrayOf(0, 0xa4.toByte(), 4, 0, 11, 0xf0.toByte()) +
            "SIGNALPAY".toByteArray() + byteArrayOf(1, 0)

        fun parse(bytes: ByteArray): String {
            val n = bytes.size
            if (n !in 3..242 || bytes[n - 2] != 0x90.toByte() || bytes[n - 1] != 0.toByte()) throw IOException()
            val uri = String(bytes, 0, n - 2, Charsets.US_ASCII)
            if (!uri.startsWith("upi://pay?pa=") || uri.any { it.code !in 33..126 }) throw IOException()
            return uri // The same Rust parser used by camera and image scans checks all fields.
        }
    }
}

class AddressService : HostApduService() {
    companion object {
        // Accessed only on the Android main thread.
        private var active: Pair<AddressExchange, () -> Unit>? = null
        fun arm(offer: AddressExchange, sent: () -> Unit) { active = offer to sent }
        fun clear() { active = null }
    }

    override fun processCommandApdu(command: ByteArray?, extras: Bundle?): ByteArray {
        val current = active
        val response = current?.first?.answer(command, SystemClock.elapsedRealtime())
            ?: return byteArrayOf(0x6a, 0x82.toByte())
        clear()
        current.second()
        return response
    }

    override fun onDeactivated(reason: Int) = Unit
}

enum class Tap { PHONE, TAG, SHARE }

class NfcSession(private val activity: Activity) {
    private val main = Handler(Looper.getMainLooper())
    private var sequence = 0L
    private var handler: ((String?, String?) -> Unit)? = null
    private val timeout = Runnable { finish(null, "Tap timed out. Bring the devices closer and try again.") }
    private var reader: NfcAdapter? = null
    private val adapter get() = runCatching { NfcAdapter.getDefaultAdapter(activity) }.getOrNull()
    val enabled get() = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
    val canShare get() = activity.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
    val busy get() = handler != null

    fun start(tap: Tap, address: String?, callback: (String?, String?) -> Unit) {
        if (busy) return
        handler = callback
        val request = ++sequence
        try {
            val nfc = adapter
            if (nfc == null || !nfc.isEnabled || !activity.hasWindowFocus()) {
                return finish(null, "NFC unavailable. Check your settings or use a QR.")
            }
            if (tap == Tap.SHARE) {
                if (!canShare || address == null) return finish(null, "Sharing unavailable. Show the QR instead.")
                AddressService.arm(AddressExchange(address, SystemClock.elapsedRealtime())) {
                    if (sequence == request) finish(null, null)
                }
            } else {
                val flags = if (tap == Tap.PHONE) NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
                    else NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                        NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V
                reader = nfc
                nfc.enableReaderMode(activity, { tag ->
                    val result = runCatching { read(tag, tap) }.getOrNull()
                    main.post {
                        if (sequence == request) {
                            finish(result, if (result == null) "No compatible UPI address found. Try the QR instead." else null)
                        }
                    }
                }, flags, null)
            }
            main.postDelayed(timeout, 30_000)
        } catch (invalid: IllegalArgumentException) {
            finish(null, "Cannot share these details by NFC. Use the QR instead.")
        } catch (_: RuntimeException) {
            finish(null, "NFC unavailable. Try the QR instead.")
        }
    }

    private fun read(tag: Tag, tap: Tap): String {
        if (tap == Tap.PHONE) {
            return (IsoDep.get(tag) ?: throw IOException()).use {
                it.connect()
                it.timeout = 1800
                AddressExchange.parse(it.transceive(AddressExchange.SELECT))
            }
        }
        val record = Ndef.get(tag)?.cachedNdefMessage?.records?.singleOrNull() ?: throw IOException()
        if (record.tnf != NdefRecord.TNF_WELL_KNOWN || !record.type.contentEquals(NdefRecord.RTD_URI)) throw IOException()
        return record.toUri()?.takeIf { it.scheme.equals("upi", true) }?.toString() ?: throw IOException()
    }

    private fun finish(uri: String?, error: String?) {
        val reply = handler ?: return
        stop()
        reply(uri, error)
    }

    fun stop() {
        if (!busy) return
        sequence++
        handler = null
        main.removeCallbacks(timeout)
        AddressService.clear()
        runCatching { reader?.disableReaderMode(activity) }
        reader = null
    }
}
