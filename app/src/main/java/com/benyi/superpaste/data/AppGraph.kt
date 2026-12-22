package com.benyi.superpaste.data

import android.content.Context
import com.benyi.superpaste.data.db.AppDatabase
import com.benyi.superpaste.data.repository.CleanHistoryRepository
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.data.repository.RuleRepository
import com.benyi.superpaste.data.settings.SettingsRepository
import com.benyi.superpaste.security.DbKeyManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * 手工依赖注入的总入口（MoTodo 同款）。
 * 在 SuperPasteApp.onCreate 里 init 一次，之后各处直接取 AppGraph.xxx。
 *
 * 数据库实例不是永久的：切换「本地加密」时整个库会被关掉重建，所以取库一律走 [database]，
 * 响应式查询靠 [databaseSession] 感知实例更换。
 */
object AppGraph {

    private lateinit var appContext: Context

    lateinit var settings: SettingsRepository
        private set
    lateinit var records: RecordRepository
        private set
    lateinit var rules: RuleRepository
        private set
    lateinit var cleanHistory: CleanHistoryRepository
        private set
    lateinit var migrator: EncryptionMigrator
        private set

    /** 加密切换在 IO 线程写 instance、主线程读，需要保证可见性 */
    @Volatile
    private var instance: AppDatabase? = null
    private val session = MutableStateFlow(0)

    /** 每换一次数据库实例就加一 */
    val databaseSession: StateFlow<Int> = session.asStateFlow()

    val database: AppDatabase
        get() = instance ?: error("AppGraph 尚未初始化")

    /** 启动自检发现的问题，给设置页显示；null 表示一切正常 */
    @Volatile
    var startupIssue: String? = null
        private set

    /** 设置页把启动自检的说明展示过一次后清掉 */
    fun clearStartupIssue() {
        startupIssue = null
    }

    fun context(): Context = appContext

    fun init(context: Context) {
        if (instance != null) return
        synchronized(this) {
            if (instance != null) return
            appContext = context.applicationContext
            settings = SettingsRepository(appContext)
            records = RecordRepository { database }
            rules = RuleRepository { database }
            cleanHistory = CleanHistoryRepository { database }
            migrator = EncryptionMigrator(appContext)
            openDatabase(initialMode(), quarantineOnFailure = true)
        }
    }

    /** 迁移成功后用目标模式重开。这里不隔离文件：打不开就让迁移器去回滚 */
    fun reopenDatabase(encrypted: Boolean) {
        runCatching { instance?.close() }
        instance = null
        openDatabase(encrypted, quarantineOnFailure = false)
    }

    /** 最后的兜底：按给定模式重开，打不开就把旧库封存并新建空库 */
    fun recoverDatabase(encrypted: Boolean) {
        runCatching { instance?.close() }
        instance = null
        openDatabase(encrypted, quarantineOnFailure = true)
    }

    /**
     * 决定启动时用哪种模式开库。
     * 已有库文件时以文件头的实际状态为准：设置与文件对不上，说明上次切换加密没走完，
     * 这时按实际状态打开并校正设置，数据一个字节都不动。
     */
    private fun initialMode(): Boolean {
        val wanted = runCatching { runBlocking { settings.snapshot().encryptDb } }.getOrDefault(true)
        val actual = AppDatabase.isFileEncrypted(appContext) ?: return wanted
        if (actual != wanted) {
            startupIssue = "上次切换本地加密没有完成，已按数据库文件的实际状态打开，需要的话请在设置页重新切换。"
            runBlocking { settings.update { it.copy(encryptDb = actual) } }
        }
        return actual
    }

    private fun openDatabase(encrypted: Boolean, quarantineOnFailure: Boolean) {
        var built: AppDatabase? = null
        try {
            // build 与真正开库都要在保护内：密钥文件损坏时 build 里就会抛 DbKeyException，
            // 不进 try 的话应用会启动崩溃循环，隔离兜底根本没机会跑
            built = AppDatabase.build(appContext, encrypted)
            // 真正开一次库：密钥不对、文件损坏都在这一步暴露
            runBlocking { built.recordDao().count() }
        } catch (e: Exception) {
            runCatching { built?.close() }
            if (!quarantineOnFailure) throw e
            startupIssue = quarantineAndRebuild(encrypted)
            built = AppDatabase.build(appContext, encrypted)
            runBlocking { built.recordDao().count() }
        }
        instance = built
        session.value = session.value + 1
    }

    /** 把打不开的库文件和密钥挪到 lost/ 封存，返回给用户看的说明 */
    private fun quarantineAndRebuild(encrypted: Boolean): String {
        val stamp = System.currentTimeMillis()
        val dir = File(appContext.noBackupFilesDir, "lost").apply { mkdirs() }
        var movedDb = false
        for (suffix in listOf("", "-wal", "-shm", "-journal")) {
            val f = appContext.getDatabasePath(AppDatabase.DB_NAME + suffix)
            if (f.exists() && f.renameTo(File(dir, "${f.name}.$stamp"))) movedDb = true
        }
        val movedKey = encrypted && DbKeyManager.quarantineAndReset(appContext) != null
        return when {
            movedDb -> "启动时数据库打不开，旧库文件已封存在应用私有目录 lost/ 下，现在用的是新建的空库。"
            movedKey -> "启动时数据库密钥异常，已封存旧密钥并重新生成。"
            else -> "启动时数据库异常，已重建。"
        }
    }
}
