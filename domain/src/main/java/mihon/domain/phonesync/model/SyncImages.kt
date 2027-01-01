package mihon.domain.phonesync.model

import java.security.MessageDigest

/** The largest image file either app accepts. */
const val MAX_IMAGE_SIZE = 30 * 1024 * 1024

fun ByteArray.sha256(): String {
    return MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }
}

/** Whether a received file is what was asked for and starts like a JPEG, PNG, WebP, GIF or AVIF, as the PC checks. */
fun ByteArray.isAcceptableImage(sha256: String): Boolean {
    if (size > MAX_IMAGE_SIZE || !hasImageSignature()) return false
    return sha256().equals(sha256, ignoreCase = true)
}

private fun ByteArray.hasImageSignature(): Boolean {
    return startsWith(0xFF, 0xD8, 0xFF) ||
        startsWith(0x89, 'P'.code, 'N'.code, 'G'.code) ||
        startsWithText("GIF8") ||
        (startsWithText("RIFF") && textAt(8, "WEBP")) ||
        (textAt(4, "ftyp") && (textAt(8, "avif") || textAt(8, "avis")))
}

private fun ByteArray.startsWith(vararg bytes: Int): Boolean {
    return size >= bytes.size && bytes.indices.all { this[it] == bytes[it].toByte() }
}

private fun ByteArray.startsWithText(text: String): Boolean = textAt(0, text)

private fun ByteArray.textAt(offset: Int, text: String): Boolean {
    return size >= offset + text.length && text.indices.all { this[offset + it] == text[it].code.toByte() }
}
