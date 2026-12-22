package com.benyi.superpaste.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 数据库密钥管理。
 * 首次启动随机生成 32 字节密钥，用 Android Keystore 里的一把 AES-GCM 密钥加密后落到应用私有目录；
 * 之后每次启动解密取回。密钥明文只在内存里短暂存在。
 *
 * 已知边界（写进交付说明）：Keystore 密钥与设备绑定。换机、卸载重装、恢复出厂都会让旧库无法解开，
 * 所以记录的长期安全靠「导出备份」，而不是靠这块密钥。
 */
object DbKeyManager {

    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "superpaste_db_key"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val KEY_FILE = "db_key.bin"
    private const val KEY_BYTES = 32
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val FORMAT_VERSION: Byte = 1

    @Volatile
    private var cached: ByteArray? = null

    /** 取数据库密钥；没有就生成一把并落盘 */
    fun getOrCreate(context: Context): ByteArray {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val file = File(context.noBackupFilesDir, KEY_FILE)
            val key = if (file.exists() && file.length() > 0) {
                unseal(file.readBytes()) ?: throw DbKeyException("数据库密钥文件无法解开")
            } else {
                val fresh = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
                writeAtomically(file, seal(fresh))
                fresh
            }
            cached = key
            return key
        }
    }

    /**
     * 库打不开时的兜底：把现有密钥文件改名封存，再生成一把新的。
     * 返回封存后的文件路径，供设置页提示。
     */
    fun quarantineAndReset(context: Context): String? {
        cached = null
        val file = File(context.noBackupFilesDir, KEY_FILE)
        var moved: String? = null
        if (file.exists()) {
            val target = File(context.noBackupFilesDir, "$KEY_FILE.lost-${System.currentTimeMillis()}")
            if (file.renameTo(target)) moved = target.name
        }
        return moved
    }

    /** 只清内存缓存，测试或迁移后重新读取用 */
    fun forgetCached() {
        cached = null
    }

    private fun writeAtomically(file: File, data: ByteArray) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(data)
        if (!tmp.renameTo(file)) {
            file.writeBytes(data)
            tmp.delete()
        }
    }

    private fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey(create = true))
        val iv = cipher.iv
        val sealed = cipher.doFinal(plain)
        val out = ByteArray(1 + 1 + iv.size + sealed.size)
        out[0] = FORMAT_VERSION
        out[1] = iv.size.toByte()
        iv.copyInto(out, 2)
        sealed.copyInto(out, 2 + iv.size)
        return out
    }

    private fun unseal(data: ByteArray): ByteArray? {
        return try {
            if (data.size < 3 || data[0] != FORMAT_VERSION) return null
            val ivLen = data[1].toInt()
            if (ivLen <= 0 || data.size < 2 + ivLen + TAG_BITS / 8) return null
            val iv = data.copyOfRange(2, 2 + ivLen)
            val sealed = data.copyOfRange(2 + ivLen, data.size)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, keystoreKey(create = false), GCMParameterSpec(TAG_BITS, iv))
            cipher.doFinal(sealed)
        } catch (e: Exception) {
            null
        }
    }

    private fun keystoreKey(create: Boolean): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        if (!create) throw DbKeyException("Keystore 里没有数据库密钥")
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}

class DbKeyException(message: String) : RuntimeException(message)
