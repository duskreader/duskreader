package mihon.domain.phonesync.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

/**
 * What the phone needs to pair with Duskreader PC, scanned or typed in from its Phone sync page.
 *
 * @param addresses the PC's addresses as `host:port`, to try in order.
 * @param fingerprint the SHA-256 of the PC's certificate in upper-case hex, or null until the user compared the one of
 * the PC that answered with the one the PC's page shows.
 */
data class PairingInvite(
    val addresses: List<String>,
    val code: String,
    val fingerprint: String?,
) {
    companion object {
        const val DEFAULT_PORT = 4591
        private const val FINGERPRINT_LENGTH = 64
        private const val CODE_LENGTH = 8
        private const val QR_VERSION = 1
        private val json = Json { ignoreUnknownKeys = true }

        fun typedIn(address: String, code: String): PairingInvite? {
            val normalizedAddress = normalizeAddress(address) ?: return null
            val normalizedCode = normalizeCode(code) ?: return null
            return PairingInvite(listOf(normalizedAddress), normalizedCode, fingerprint = null)
        }

        /** Reads the QR code of the PC's Phone sync page, or gives null when it's another code. */
        fun scanned(text: String): PairingInvite? {
            val qr = runCatching { json.decodeFromString<QrCode>(text) }.getOrNull() ?: return null
            if (qr.duskreaderSync != QR_VERSION) return null
            return PairingInvite(
                addresses = qr.addresses.mapNotNull(::normalizeAddress).ifEmpty { return null },
                code = normalizeCode(qr.code) ?: return null,
                fingerprint = normalizeFingerprint(qr.fingerprint) ?: return null,
            )
        }

        /** Takes `192.168.1.20`, `192.168.1.20:4591` or `https://192.168.1.20:4591/`, and gives `host:port`. */
        fun normalizeAddress(address: String): String? {
            val trimmed = address.trim().removePrefix("https://").trimEnd('/')
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it == '/' || it == '@' }) return null
            val uri = runCatching { URI("https://$trimmed") }.getOrNull() ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port == -1) DEFAULT_PORT else uri.port
            return "$host:$port"
        }

        /** The code is shown as `K7QM-4XPD`, and can be typed in any case, with or without the dash. */
        fun normalizeCode(code: String): String? {
            val letters = code.filter { it.isLetterOrDigit() }.uppercase()
            return letters.takeIf { it.length == CODE_LENGTH }?.let { "${it.take(4)}-${it.drop(4)}" }
        }

        /** Takes the fingerprint as hex, with or without colons, and gives it in upper case without them. */
        fun normalizeFingerprint(fingerprint: String): String? {
            val hex = fingerprint.filter { it != ':' && !it.isWhitespace() }.uppercase()
            return hex.takeIf {
                it.length == FINGERPRINT_LENGTH &&
                    it.all { char -> char in '0'..'9' || char in 'A'..'F' }
            }
        }
    }

    @Serializable
    private class QrCode(
        val duskreaderSync: Int,
        val code: String,
        val addresses: List<String>,
        val fingerprint: String,
    )
}

/** The fingerprint as the PC's Phone sync page shows it, in pairs with colons: `AB:CD:…`. */
fun String.displayedFingerprint(): String = chunked(2).joinToString(":")
