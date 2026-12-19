package com.offlineshare.utils

import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Local encryption for transfer PIN, SafeBox, and secure notes.
 *
 * NAG1 — AES-256-GCM (authenticated) for small buffers.
 * NAG2 — AES-256-CTR stream + HMAC-SHA256 trailer for integrity on large files.
 *
 * Key derivation: PBKDF2-HMAC-SHA256, 200k iterations, random 16-byte salt.
 */
object CryptoUtils {
    private const val ITERATIONS = 200_000
    private const val KEY_LEN = 256
    private const val GCM_TAG = 128
    private const val H1 = "NAG1"
    private const val H2 = "NAG2" // legacy CTR without MAC (still readable)
    private const val H3 = "NAG3" // CTR + HMAC-SHA256 (32-byte tag at end)

    const val MAX_ENCRYPT_BYTES = Long.MAX_VALUE

    fun encrypt(data: ByteArray, pin: String): ByteArray {
        if (pin.isBlank()) return data
        require(pin.length >= 4) { "رمز باید حداقل ۴ کاراکتر باشد" }
        val salt = random(16)
        val iv = random(12)
        val key = derive(pin, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG, iv))
        val out = H1.toByteArray() + salt + iv + cipher.doFinal(data)
        wipe(key.encoded)
        return out
    }

    fun decrypt(data: ByteArray, pin: String): ByteArray {
        if (pin.isBlank()) return data
        if (data.size < 4) throw IllegalArgumentException("داده نامعتبر")
        val magic = String(data, 0, 4)
        if (magic == H1) {
            if (data.size < 4 + 16 + 12 + 16) throw IllegalArgumentException("داده نامعتبر")
            val salt = data.copyOfRange(4, 20)
            val iv = data.copyOfRange(20, 32)
            val encrypted = data.copyOfRange(32, data.size)
            val key = derive(pin, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG, iv))
            return try {
                cipher.doFinal(encrypted).also { wipe(key.encoded) }
            } catch (_: Exception) {
                throw IllegalArgumentException("رمز اشتباه است یا داده خراب شده")
            }
        }
        throw IllegalArgumentException("فرمت رمز پشتیبانی نمی‌شود")
    }

    /**
     * Stream encrypt with NAG3: header + ciphertext + HMAC-SHA256(ciphertext).
     * Uses explicit update loop so MAC covers ciphertext.
     */
    fun encryptStreamSecure(input: InputStream, out: OutputStream, pin: String) {
        require(pin.length >= 4) { "رمز باید حداقل ۴ کاراکتر باشد" }
        val salt = random(16)
        val iv = random(16)
        val key = derive(pin, salt)
        val macKey = deriveMac(pin, salt)
        out.write(H3.toByteArray())
        out.write(salt)
        out.write(iv)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, IvParameterSpec(iv))
        val mac = Mac.getInstance("HmacSHA256").apply { init(macKey) }
        val plain = ByteArray(1024 * 1024)
        var n: Int
        while (input.read(plain).also { n = it } != -1) {
            val enc = cipher.update(plain, 0, n)
            if (enc != null && enc.isNotEmpty()) {
                out.write(enc)
                mac.update(enc)
            }
        }
        val final = cipher.doFinal()
        if (final.isNotEmpty()) {
            out.write(final)
            mac.update(final)
        }
        out.write(mac.doFinal())
        wipe(key.encoded)
        wipe(macKey.encoded)
    }

    /** Prefer NAG3; keep name encryptStream for call sites. */
    fun encryptStream(input: InputStream, out: OutputStream, pin: String) =
        encryptStreamSecure(input, out, pin)

    fun decryptStream(input: InputStream, out: OutputStream, pin: String) {
        val header = ByteArray(4)
        if (input.read(header) != 4) throw IllegalArgumentException("داده نامعتبر")
        when (String(header)) {
            H3 -> decryptNag3(input, out, pin)
            H2 -> decryptNag2(input, out, pin)
            H1 -> {
                val rest = input.readBytes()
                out.write(decrypt(header + rest, pin))
            }
            else -> throw IllegalArgumentException("این فایل رمزگذاری نشده یا خراب است")
        }
    }

    private fun decryptNag2(input: InputStream, out: OutputStream, pin: String) {
        val salt = ByteArray(16)
        val iv = ByteArray(16)
        if (input.read(salt) != 16 || input.read(iv) != 16) throw IllegalArgumentException("داده نامعتبر")
        val key = derive(pin, salt)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv))
        CipherInputStream(input, cipher).use { cis -> cis.copyTo(out, 1024 * 1024) }
        wipe(key.encoded)
    }

    private fun decryptNag3(input: InputStream, out: OutputStream, pin: String) {
        val salt = ByteArray(16)
        val iv = ByteArray(16)
        if (input.read(salt) != 16 || input.read(iv) != 16) throw IllegalArgumentException("داده نامعتبر")
        val tmp = java.io.File.createTempFile("nag3_", ".bin")
        try {
            java.io.FileOutputStream(tmp).use { input.copyTo(it, 1024 * 1024) }
            val total = tmp.length()
            if (total < 32) throw IllegalArgumentException("داده نامعتبر")
            val cipherLen = total - 32
            val tag = ByteArray(32)
            java.io.RandomAccessFile(tmp, "r").use { raf ->
                raf.seek(cipherLen)
                raf.readFully(tag)
            }
            val macKey = deriveMac(pin, salt)
            val mac = Mac.getInstance("HmacSHA256").apply { init(macKey) }
            java.io.FileInputStream(tmp).use { fis ->
                val buf = ByteArray(1024 * 1024)
                var left = cipherLen
                while (left > 0) {
                    val n = fis.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n <= 0) break
                    mac.update(buf, 0, n)
                    left -= n
                }
            }
            if (!constantTimeEquals(mac.doFinal(), tag)) {
                throw IllegalArgumentException("رمز اشتباه است یا داده دستکاری شده")
            }
            val key = derive(pin, salt)
            val cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv))
            java.io.FileInputStream(tmp).use { fis ->
                val limited = object : InputStream() {
                    var left = cipherLen
                    override fun read(): Int {
                        if (left <= 0) return -1
                        val r = fis.read()
                        if (r >= 0) left--
                        return r
                    }
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        if (left <= 0) return -1
                        val n = fis.read(b, off, minOf(len.toLong(), left).toInt())
                        if (n > 0) left -= n
                        return n
                    }
                }
                CipherInputStream(limited, cipher).use { cis -> cis.copyTo(out, 1024 * 1024) }
            }
            wipe(key.encoded)
            wipe(macKey.encoded)
        } finally {
            tmp.delete()
        }
    }

    /**
     * 0=weak … 3=strong. Used for UI hints only (not a hard block).
     */
    fun pinStrength(pin: String): Int {
        if (pin.length < 4) return 0
        var s = 0
        if (pin.length >= 8) s++
        if (pin.any { it.isDigit() } && pin.any { it.isLetter() }) s++
        if (pin.any { !it.isLetterOrDigit() }) s++
        if (pin.length >= 12) s++
        return s.coerceIn(0, 3)
    }

    fun isEncryptedMagic(first4: ByteArray): Boolean {
        if (first4.size < 4) return false
        val s = String(first4, 0, 4)
        return s == H1 || s == H2 || s == H3
    }

    /** Public PBKDF2 for SafeBox / PIN hashing. */
    fun deriveKey(pin: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin, salt, iterations, KEY_LEN)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun derive(pin: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LEN)
        return try {
            SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** Separate MAC key from same PIN/salt with domain separation. */
    private fun deriveMac(pin: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val mixed = salt + "MAC".toByteArray()
        val spec = PBEKeySpec(pin.toCharArray(), mixed, ITERATIONS, KEY_LEN)
        return try {
            SecretKeySpec(factory.generateSecret(spec).encoded, "HmacSHA256")
        } finally {
            spec.clearPassword()
        }
    }

    private fun random(n: Int) = ByteArray(n).also { SecureRandom().nextBytes(it) }

    private fun wipe(b: ByteArray?) {
        if (b != null) SecureRandom().nextBytes(b)
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var r = 0
        for (i in a.indices) r = r or (a[i].toInt() xor b[i].toInt())
        return r == 0
    }

    /** Store-safe PIN verifier (PBKDF2, not reversible). */
    fun hashPin(pin: String, salt: ByteArray = random(16)): Pair<ByteArray, ByteArray> {
        require(pin.length >= 4)
        val hash = pbkdf2Raw(pin, salt, 32)
        return salt to hash
    }

    fun verifyPin(pin: String, salt: ByteArray, expectedHash: ByteArray): Boolean {
        val got = pbkdf2Raw(pin, salt, expectedHash.size)
        return constantTimeEquals(got, expectedHash)
    }

    private fun pbkdf2Raw(pin: String, salt: ByteArray, len: Int): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, len * 8)
        return factory.generateSecret(spec).encoded
    }
}
