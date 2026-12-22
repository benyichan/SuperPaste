package com.benyi.superpaste.domain.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 导出备份的可选加密。文件格式：
 * 4 字节魔数 "SPBK" + 1 字节版本 + 1 字节保留 + 16 字节盐 + 12 字节 IV + AES-256-GCM 密文（含 16 字节认证标签）。
 * 密钥由密码经 PBKDF2-HMAC-SHA256 派生，派生迭代 15 万次。
 * 纯 JDK 加密接口，JVM 单测可直接跑。
 */
object BackupCrypto {

    private const val MAGIC = "SPBK"
    private const val VERSION: Byte = 1
    private const val HEADER = 6
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val ITERATIONS = 150_000

    private val random = SecureRandom()

    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size > HEADER + SALT_LEN + IV_LEN + TAG_BITS / 8 &&
            bytes[0] == 'S'.code.toByte() && bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'B'.code.toByte() && bytes[3] == 'K'.code.toByte()

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        require(password.isNotEmpty()) { "密码不能为空" }
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, derive(password, salt), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(MAGIC.toByteArray())
        cipher.updateAAD(byteArrayOf(VERSION))
        val sealed = cipher.doFinal(plain)
        val out = ByteArray(HEADER + SALT_LEN + IV_LEN + sealed.size)
        MAGIC.toByteArray().copyInto(out, 0, 0, 4)
        out[4] = VERSION
        out[5] = 0
        salt.copyInto(out, HEADER)
        iv.copyInto(out, HEADER + SALT_LEN)
        sealed.copyInto(out, HEADER + SALT_LEN + IV_LEN)
        return out
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (!isEncrypted(data)) throw BackupException("文件头不是加密备份格式")
        if (data[4] != VERSION) throw BackupException("不认识的加密备份版本：${data[4]}")
        val salt = data.copyOfRange(HEADER, HEADER + SALT_LEN)
        val iv = data.copyOfRange(HEADER + SALT_LEN, HEADER + SALT_LEN + IV_LEN)
        val sealed = data.copyOfRange(HEADER + SALT_LEN + IV_LEN, data.size)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, derive(password, salt), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(MAGIC.toByteArray())
            cipher.updateAAD(byteArrayOf(VERSION))
            cipher.doFinal(sealed)
        } catch (e: Exception) {
            throw BackupException("密码不正确，或文件已损坏")
        }
    }

    private fun derive(password: CharArray, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
