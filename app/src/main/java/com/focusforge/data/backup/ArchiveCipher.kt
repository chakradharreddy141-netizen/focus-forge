package com.focusforge.data.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Version 1 fixes the KDF parameters, header size and cipher. Authenticate the whole header. */
internal object ArchiveCipher {
    const val MAX = 24 * 1024 * 1024
    private val magic = "FFVAULT1".toByteArray(Charsets.US_ASCII)
    private const val SALT = 16
    private const val NONCE = 12
    private const val HEADER = 8 + SALT + NONCE

    private fun cipher(mode: Int, header: ByteArray, password: CharArray): Cipher {
        val spec = PBEKeySpec(password, header.copyOfRange(8, 8 + SALT), 600_000, 256)
        val raw = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally { spec.clearPassword() }
        try {
            return Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(raw, "AES"), GCMParameterSpec(128, header, 8 + SALT, NONCE))
                updateAAD(header)
            }
        } finally { raw.fill(0) }
    }

    fun seal(data: ByteArray, password: CharArray): ByteArray {
        require(password.size >= 12 && data.size in 1..MAX)
        val header = ByteArray(HEADER).also { SecureRandom().nextBytes(it) }
        magic.copyInto(header)
        return header + cipher(Cipher.ENCRYPT_MODE, header, password).doFinal(data)
    }

    fun open(data: ByteArray, password: CharArray): ByteArray {
        require(data.size in (HEADER + 17)..(MAX + HEADER + 16))
        require(data.copyOfRange(0, 8).contentEquals(magic))
        return cipher(Cipher.DECRYPT_MODE, data.copyOfRange(0, HEADER), password)
            .doFinal(data, HEADER, data.size - HEADER)
    }
}
