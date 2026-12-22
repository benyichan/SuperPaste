package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.backup.BackupCrypto
import com.benyi.superpaste.domain.backup.BackupException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    private val plain = """{"format":"SuperPaste-Backup","content":"张三 13812345678"}""".toByteArray(Charsets.UTF_8)

    @Test
    fun 加密后再用同一密码解密_内容一致() {
        val sealed = BackupCrypto.encrypt(plain, "密码 abc".toCharArray())
        assertTrue(BackupCrypto.isEncrypted(sealed))
        assertFalse(String(sealed, 0, plain.size.coerceAtMost(sealed.size), Charsets.ISO_8859_1).contains("张三"))
        assertArrayEquals(plain, BackupCrypto.decrypt(sealed, "密码 abc".toCharArray()))
    }

    @Test
    fun 密码不对或文件被改_解密失败并给出原因() {
        val sealed = BackupCrypto.encrypt(plain, "正确密码".toCharArray())
        val wrong = assertThrows(BackupException::class.java) { BackupCrypto.decrypt(sealed, "错误密码".toCharArray()) }
        assertTrue(wrong.message!!.contains("密码"))
        val tampered = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 0x01).toByte() }
        assertThrows(BackupException::class.java) { BackupCrypto.decrypt(tampered, "正确密码".toCharArray()) }
    }

    @Test
    fun 普通文本不会被误判为加密文件() {
        assertFalse(BackupCrypto.isEncrypted(plain))
        assertThrows(BackupException::class.java) { BackupCrypto.decrypt(plain, "x".toCharArray()) }
    }

    @Test
    fun 每次加密的盐和向量都不同() {
        val a = BackupCrypto.encrypt(plain, "p".toCharArray())
        val b = BackupCrypto.encrypt(plain, "p".toCharArray())
        assertFalse(a.contentEquals(b))
    }
}
