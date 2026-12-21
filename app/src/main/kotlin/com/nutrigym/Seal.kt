package com.nutrigym

import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** A copy that needs its password: none was given, or [wrong] one. */
class Locked(val wrong: Boolean) : Exception()

/**
 * Copies with a password. The file: [MAGIC], salt, IV, the zip in AES-256-CTR and at the end an HMAC-SHA256 of all
 * that came before. Both keys come from the password (PBKDF2, 120 000 rounds) with a salt of its own each time.
 * It goes by pieces, never whole in memory: a copy with many photos can be hundreds of MB. (AES-GCM, as Android
 * has it, keeps the whole file in memory to open it.)
 */
object Seal {
    private val MAGIC = "AVOCADO-SEALED-2".toByteArray()
    private const val MAC = 32

    private fun keys(password: String, salt: ByteArray): Pair<SecretKeySpec, SecretKeySpec> {
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, 120_000, 512)).encoded
        return SecretKeySpec(k.copyOfRange(0, 32), "AES") to SecretKeySpec(k.copyOfRange(32, 64), "HmacSHA256")
    }
    private fun ctr(mode: Int, key: SecretKeySpec, iv: ByteArray) = Cipher.getInstance("AES/CTR/NoPadding").apply { init(mode, key, IvParameterSpec(iv)) }

    /** Writes the head now; what is written to the stream goes sealed, and the seal goes on closing it. */
    fun close(out: OutputStream, password: String): OutputStream {
        val r = SecureRandom(); val salt = ByteArray(16).also(r::nextBytes); val iv = ByteArray(16).also(r::nextBytes)
        val (aes, hmac) = keys(password, salt)
        val cipher = ctr(Cipher.ENCRYPT_MODE, aes, iv)
        val mac = Mac.getInstance("HmacSHA256").apply { init(hmac) }
        val head = MAGIC + salt + iv
        out.write(head); mac.update(head)
        return object : FilterOutputStream(out) {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) { cipher.update(b, off, len)?.let { mac.update(it); out.write(it) } }
            private var shut = false
            override fun close() { if (shut) return; shut = true; cipher.doFinal()?.let { mac.update(it); out.write(it) }; out.write(mac.doFinal()); out.flush(); out.close() }
        }
    }

    /**
     * What to read: the copy as it is, or opened with [password]. It is first kept in [temp], to check the seal whole
     * before giving a single byte. A sealed copy without the password, or with a wrong one, throws [Locked].
     */
    fun open(from: InputStream, password: String?, temp: File): InputStream {
        from.use { i -> temp.outputStream().use { i.copyTo(it) } }
        val size = temp.length()
        val head = ByteArray(MAGIC.size)
        val sealed = size >= MAGIC.size + 32 + MAC && RandomAccessFile(temp, "r").use { it.readFully(head); head.contentEquals(MAGIC) }
        if (!sealed) return temp.inputStream()
        if (password.isNullOrEmpty()) throw Locked(false)
        val salt = ByteArray(16); val iv = ByteArray(16); val seal = ByteArray(MAC)
        RandomAccessFile(temp, "r").use { f -> f.seek(MAGIC.size.toLong()); f.readFully(salt); f.readFully(iv); f.seek(size - MAC); f.readFully(seal) }
        val (aes, hmac) = keys(password, salt)
        val mac = Mac.getInstance("HmacSHA256").apply { init(hmac) }
        val body = size - MAC
        temp.inputStream().use { i -> val buf = ByteArray(64 * 1024); var left = body; while (left > 0) { val n = i.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (n < 0) break; mac.update(buf, 0, n); left -= n } }
        if (!MessageDigest.isEqual(mac.doFinal(), seal)) throw Locked(true)
        val start = (MAGIC.size + 32).toLong()
        val part = object : FilterInputStream(temp.inputStream().also { s -> var n = 0L; while (n < start) { val k = s.skip(start - n); if (k <= 0) { if (s.read() < 0) break; n++ } else n += k } }) {
            var left = body - start
            override fun read(): Int = if (left <= 0) -1 else super.read().also { if (it >= 0) left-- }
            override fun read(b: ByteArray, off: Int, len: Int): Int { if (left <= 0) return -1; val n = super.read(b, off, minOf(len.toLong(), left).toInt()); if (n > 0) left -= n; return n }
        }
        return CipherInputStream(part, ctr(Cipher.DECRYPT_MODE, aes, iv))
    }
}
