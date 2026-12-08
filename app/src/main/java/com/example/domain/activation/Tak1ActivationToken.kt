package com.example.domain.activation

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class Tak1ActivationPayload(
    val formatVersion: Int = Tak1ActivationTokenCodec.FORMAT_VERSION_V1,
    val keyVersion: Int = 1,
    val product: String = Tak1ActivationTokenCodec.PRODUCT_ID,
    val phone: String,
    val issuedAtEpochSeconds: Long,
    val tokenId: String,
    val access: String = Tak1ActivationTokenCodec.ACCESS_PERMANENT_AI
)

data class ParsedTak1Token(
    val canonicalCode: String,
    val payloadBytes: ByteArray,
    val signatureBytes: ByteArray,
    val payload: Tak1ActivationPayload
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ParsedTak1Token) return false
        return canonicalCode == other.canonicalCode &&
            payloadBytes.contentEquals(other.payloadBytes) &&
            signatureBytes.contentEquals(other.signatureBytes) &&
            payload == other.payload
    }

    override fun hashCode(): Int {
        var result = canonicalCode.hashCode()
        result = 31 * result + payloadBytes.contentHashCode()
        result = 31 * result + signatureBytes.contentHashCode()
        result = 31 * result + payload.hashCode()
        return result
    }
}

/**
 * Canonical binary payload + ECDSA P-256 signature envelope encoded with RFC 4648 Base32.
 *
 * Canonical binary payload guarantees byte-for-byte determinism across Android and Windows tools
 * (unlike unordered JSON serialization):
 *   [4B MAGIC "TAK1"]
 *   [1B formatVersion = 1]
 *   [1B keyVersion (1..127)]
 *   [2B productLen][UTF-8 product]
 *   [2B phoneLen][UTF-8 normalized phone "989xxxxxxxxx"]
 *   [8B issuedAtEpochSeconds (big-endian int64)]
 *   [2B tokenIdLen][UTF-8 tokenId]
 *   [2B accessLen][UTF-8 access]
 *
 * Wire envelope (Base32 without padding, prefixed with `TAK1-` and grouped every 5 chars):
 *   [2B payloadLen][payloadBytes][signatureBytes]
 */
object Tak1ActivationTokenCodec {

    const val PREFIX = "TAK1-"
    const val MAGIC_TEXT = "TAK1"
    const val FORMAT_VERSION_V1 = 1
    const val PRODUCT_ID = "TAK1"
    const val ACCESS_PERMANENT_AI = "PERMANENT_AI"
    const val MAX_RAW_CODE_LENGTH = 512
    const val MAX_PAYLOAD_BYTES = 256
    const val MIN_DER_SIG_BYTES = 64
    const val MAX_DER_SIG_BYTES = 80

    fun serializePayloadCanonical(payload: Tak1ActivationPayload): ByteArray {
        val productBytes = payload.product.toByteArray(StandardCharsets.UTF_8)
        val phoneBytes = payload.phone.toByteArray(StandardCharsets.UTF_8)
        val tokenIdBytes = payload.tokenId.toByteArray(StandardCharsets.UTF_8)
        val accessBytes = payload.access.toByteArray(StandardCharsets.UTF_8)

        require(payload.formatVersion in 1..127) { "Invalid formatVersion" }
        require(payload.keyVersion in 1..127) { "Invalid keyVersion" }
        require(productBytes.size in 1..64) { "Invalid product size" }
        require(phoneBytes.size in 1..32) { "Invalid phone size" }
        require(tokenIdBytes.size in 1..64) { "Invalid tokenId size" }
        require(accessBytes.size in 1..64) { "Invalid access size" }

        val out = ByteArrayOutputStream(64 + productBytes.size + phoneBytes.size + tokenIdBytes.size + accessBytes.size)
        out.write(MAGIC_TEXT.toByteArray(StandardCharsets.US_ASCII))
        out.write(payload.formatVersion)
        out.write(payload.keyVersion)
        writeLengthPrefixedUtf8(out, productBytes)
        writeLengthPrefixedUtf8(out, phoneBytes)
        val timeBuf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(payload.issuedAtEpochSeconds)
        out.write(timeBuf.array())
        writeLengthPrefixedUtf8(out, tokenIdBytes)
        writeLengthPrefixedUtf8(out, accessBytes)
        return out.toByteArray()
    }

    fun encodeSignedEnvelope(payloadBytes: ByteArray, signatureBytes: ByteArray): String {
        require(payloadBytes.size in 1..MAX_PAYLOAD_BYTES) { "Invalid payload length" }
        require(signatureBytes.size in MIN_DER_SIG_BYTES..MAX_DER_SIG_BYTES) { "Invalid ECDSA DER signature length" }

        val totalLen = 2 + payloadBytes.size + signatureBytes.size
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.BIG_ENDIAN)
        buf.putShort(payloadBytes.size.toShort())
        buf.put(payloadBytes)
        buf.put(signatureBytes)

        val encoded = Base32Codec.encodeNoPadding(buf.array())
        return PREFIX + encoded.chunked(5).joinToString("-")
    }

    fun normalizeCodeText(rawCode: String): String {
        val trimmed = rawCode.trim()
            .replace("\u200C", "")
            .replace("\u200F", "")
            .replace("\u200E", "")
            .uppercase()
        val body = if (trimmed.startsWith("TAK1")) {
            trimmed.removePrefix("TAK1")
        } else {
            return ""
        }
        val base32Body = buildString(body.length) {
            for (ch in body) {
                when {
                    ch in 'A'..'Z' || ch in '2'..'7' -> append(ch)
                    ch == '-' || ch == ' ' || ch == '\n' || ch == '\r' || ch == '\t' -> Unit
                    else -> return ""
                }
            }
        }
        if (base32Body.isEmpty()) return ""
        return PREFIX + base32Body.chunked(5).joinToString("-")
    }

    fun parse(rawCode: String): ParsedTak1Token? {
        if (rawCode.length > MAX_RAW_CODE_LENGTH) return null
        val canonicalCode = normalizeCodeText(rawCode)
        if (canonicalCode.isEmpty()) return null

        val rawBase32 = canonicalCode.removePrefix(PREFIX).replace("-", "")
        val envelopeBytes = Base32Codec.decodeNoPadding(rawBase32) ?: return null
        if (envelopeBytes.size < 2 + 16 + MIN_DER_SIG_BYTES) return null

        val envBuf = ByteBuffer.wrap(envelopeBytes).order(ByteOrder.BIG_ENDIAN)
        val payloadLen = envBuf.short.toInt() and 0xFFFF
        if (payloadLen !in 16..MAX_PAYLOAD_BYTES) return null
        if (2 + payloadLen > envelopeBytes.size) return null

        val payloadBytes = ByteArray(payloadLen)
        envBuf.get(payloadBytes)

        val sigLen = envelopeBytes.size - 2 - payloadLen
        if (sigLen !in MIN_DER_SIG_BYTES..MAX_DER_SIG_BYTES) return null
        val signatureBytes = ByteArray(sigLen)
        envBuf.get(signatureBytes)

        val payload = parsePayload(payloadBytes) ?: return null
        return ParsedTak1Token(
            canonicalCode = canonicalCode,
            payloadBytes = payloadBytes,
            signatureBytes = signatureBytes,
            payload = payload
        )
    }

    private fun parsePayload(bytes: ByteArray): Tak1ActivationPayload? {
        if (bytes.size < 6) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(4)
        buf.get(magic)
        if (!magic.contentEquals(MAGIC_TEXT.toByteArray(StandardCharsets.US_ASCII))) return null

        val formatVersion = buf.get().toInt() and 0xFF
        val keyVersion = buf.get().toInt() and 0xFF
        if (formatVersion != FORMAT_VERSION_V1 || keyVersion !in 1..127) return null

        val product = readLengthPrefixedUtf8(buf, maxLen = 64) ?: return null
        val phone = readLengthPrefixedUtf8(buf, maxLen = 32) ?: return null
        if (buf.remaining() < 8) return null
        val issuedAt = buf.long
        val tokenId = readLengthPrefixedUtf8(buf, maxLen = 64) ?: return null
        val access = readLengthPrefixedUtf8(buf, maxLen = 64) ?: return null

        if (buf.hasRemaining()) return null
        return Tak1ActivationPayload(
            formatVersion = formatVersion,
            keyVersion = keyVersion,
            product = product,
            phone = phone,
            issuedAtEpochSeconds = issuedAt,
            tokenId = tokenId,
            access = access
        )
    }

    private fun writeLengthPrefixedUtf8(out: ByteArrayOutputStream, bytes: ByteArray) {
        out.write((bytes.size ushr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    private fun readLengthPrefixedUtf8(buf: ByteBuffer, maxLen: Int): String? {
        if (buf.remaining() < 2) return null
        val len = buf.short.toInt() and 0xFFFF
        if (len !in 1..maxLen || buf.remaining() < len) return null
        val strBytes = ByteArray(len)
        buf.get(strBytes)
        return String(strBytes, StandardCharsets.UTF_8)
    }
}

object Base32Codec {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private val LOOKUP = IntArray(128) { -1 }.apply {
        for (i in ALPHABET.indices) {
            this[ALPHABET[i].code] = i
        }
    }

    fun encodeNoPadding(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val result = StringBuilder((data.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val index = (buffer ushr (bitsLeft - 5)) and 0x1F
                result.append(ALPHABET[index])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            result.append(ALPHABET[index])
        }
        return result.toString()
    }

    fun decodeNoPadding(encoded: String): ByteArray? {
        if (encoded.isEmpty()) return null
        val remainderBits = (encoded.length * 5) % 8
        if (remainderBits >= 5) return null

        val out = ByteArrayOutputStream((encoded.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        for (ch in encoded) {
            val code = ch.code
            if (code >= LOOKUP.size || LOOKUP[code] == -1) return null
            buffer = (buffer shl 5) or LOOKUP[code]
            bitsLeft += 5
            if (bitsLeft >= 8) {
                out.write((buffer ushr (bitsLeft - 8)) and 0xFF)
                bitsLeft -= 8
            }
        }
        // Reject non-zero trailing padding bits for strict canonical decoding
        if (bitsLeft > 0) {
            val mask = (1 shl bitsLeft) - 1
            if ((buffer and mask) != 0) return null
        }
        return out.toByteArray()
    }
}
