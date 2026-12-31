package com.yuva.attendance.util

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class GeneratedQrToken(
    val tokenId: String,
    val qrPayload: String,
    val userId: String,
    val employeeCode: String,
    val window: Long,
    val expiresAtMs: Long,
    val signature: String
)

data class ParsedQrToken(
    val userId: String,
    val employeeCode: String,
    val window: Long,
    val expiresAtMs: Long,
    val nonce: String,
    val signature: String
) {
    val tokenId: String get() = "${userId}_${window}_$nonce".replace(Regex("[^a-zA-Z0-9_\\-]"), "")
}

object CryptoUtils {
    private val random = SecureRandom()

    fun generateRandomHex(bytes: Int = 16): String {
        val buf = ByteArray(bytes)
        random.nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun hmacSha256Hex(key: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        val secretKey = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256")
        mac.init(secretKey)
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )
    }
}

object QrTokenManager {
    private const val PREFIX = "YUVAT"
    private const val VERSION = "v1"

    fun generateToken(
        userId: String,
        employeeCode: String,
        qrKey: String,
        rotationSeconds: Long = 5L,
        nowMs: Long = System.currentTimeMillis()
    ): GeneratedQrToken {
        val interval = rotationSeconds.coerceIn(5L, 60L)
        val window = (nowMs / 1000L) / interval
        val expiresAtMs = (window + 2L) * interval * 1000L
        val nonce = CryptoUtils.generateRandomHex(4)
        val body = "$userId|$employeeCode|$window|$expiresAtMs|$nonce"
        val sig = CryptoUtils.hmacSha256Hex(qrKey.ifBlank { userId }, body).take(24)
        val payload = "$PREFIX|$VERSION|$body|$sig"
        val tokenId = "${userId}_${window}_$nonce".replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        return GeneratedQrToken(
            tokenId = tokenId,
            qrPayload = payload,
            userId = userId,
            employeeCode = employeeCode,
            window = window,
            expiresAtMs = expiresAtMs,
            signature = sig
        )
    }

    fun parsePayload(raw: String): ParsedQrToken? {
        val parts = raw.trim().split("|")
        if (parts.size != 8 || parts[0] != PREFIX || parts[1] != VERSION) return null
        val userId = parts[2]
        val employeeCode = parts[3]
        val window = parts[4].toLongOrNull() ?: return null
        val expiresAtMs = parts[5].toLongOrNull() ?: return null
        val nonce = parts[6]
        val sig = parts[7]
        if (userId.isBlank() || employeeCode.isBlank() || nonce.isBlank() || sig.length < 8) return null
        return ParsedQrToken(userId, employeeCode, window, expiresAtMs, nonce, sig)
    }

    fun verifyToken(
        token: ParsedQrToken,
        qrKey: String,
        nowMs: Long = System.currentTimeMillis(),
        clockSkewMs: Long = 3000L
    ): Pair<Boolean, String?> {
        if (nowMs > token.expiresAtMs + clockSkewMs) {
            return false to "QR token expired. Ask the employee to refresh their rotating QR."
        }
        val body = "${token.userId}|${token.employeeCode}|${token.window}|${token.expiresAtMs}|${token.nonce}"
        val expected = CryptoUtils.hmacSha256Hex(qrKey.ifBlank { token.userId }, body).take(24)
        if (!CryptoUtils.constantTimeEquals(expected, token.signature)) {
            return false to "Invalid QR signature. Possible spoofed or outdated code."
        }
        return true to null
    }

    fun renderQrBitmap(value: String, size: Int = 560): Bitmap {
        val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val rowOffset = y * size
            for (x in 0 until size) {
                pixels[rowOffset + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }
}
