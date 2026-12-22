package com.benyi.superpaste.data

import android.content.Context
import androidx.room.withTransaction
import com.benyi.superpaste.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 「本地加密」开关切换时的整库迁移。
 * 流程：旧库保持打开 → 新库建在临时文件里 → 逐表拷贝 → 核对行数 → 两个库都落盘关闭
 * →      主库文件备份一份 → 临时库换名顶替主库 → 重开 → 再核对一次行数。
 *
 * 回滚底线：只有「本次迁移的备份目录已经建好」才会拿备份去覆盖主库。
 * 备份都没建成功时主库文件一个字节都没动，直接按原模式重开即可。
 */
class EncryptionMigrator(private val context: Context) {

    data class Report(val rowsCopied: Int, val backupKept: Int)

    suspend fun migrate(toEncrypted: Boolean): Report = withContext(Dispatchers.IO) {
        val previous = AppGraph.database
        deleteMigratingFiles()
        val target = AppDatabase.build(context, toEncrypted, AppDatabase.MIGRATING_NAME)
        // 本次迁移的备份目录；为 null 表示还没走到备份那一步，主库文件未被改动
        var backupDir: File? = null
        try {
            var rows = 0
            target.withTransaction {
                target.sourceDao().insertAll(previous.sourceDao().all().also { rows += it.size })
                target.recordDao().insertAll(previous.recordDao().all().also { rows += it.size })
                target.tagDao().insertAll(previous.tagDao().all().also { rows += it.size })
                target.recordTagDao().insertAll(previous.recordTagDao().all().also { rows += it.size })
                target.customRuleDao().insertAll(previous.customRuleDao().all().also { rows += it.size })
                target.searchHistoryDao().insertAll(previous.searchHistoryDao().all().also { rows += it.size })
                target.cleanHistoryDao().insertAll(previous.cleanHistoryDao().all().also { rows += it.size })
            }
            verifySame(previous, target)

            AppDatabase.checkpoint(previous)
            AppDatabase.checkpoint(target)
            previous.close()
            target.close()

            val stamp = backupMainFiles()
            backupDir = stamp
            deleteMainFiles()
            renameMigratingToMain()

            AppGraph.reopenDatabase(toEncrypted)
            val after = AppGraph.database.let { db ->
                db.sourceDao().count() + db.recordDao().count() + db.tagDao().count() +
                    db.recordTagDao().count() + db.customRuleDao().count() + db.searchHistoryDao().count() +
                    db.cleanHistoryDao().count()
            }
            check(after == rows) { "迁移后行数不一致：$after / $rows" }
            Report(rows, countBackups())
        } catch (e: Exception) {
            runCatching { previous.close() }
            runCatching { target.close() }
            deleteMigratingFiles()
            backupDir?.let { dir ->
                runCatching { restoreFrom(dir) }.exceptionOrNull()?.let(e::addSuppressed)
            }
            val reopened = runCatching { AppGraph.reopenDatabase(!toEncrypted) }
            reopened.exceptionOrNull()?.let(e::addSuppressed)
            if (reopened.isFailure) AppGraph.recoverDatabase(!toEncrypted)
            throw e
        }
    }

    private suspend fun verifySame(a: AppDatabase, b: AppDatabase) {
        fun same(name: String, x: Int, y: Int) = check(x == y) { "$name 表行数不一致：$x / $y" }
        same("source_text", a.sourceDao().count(), b.sourceDao().count())
        same("record", a.recordDao().count(), b.recordDao().count())
        same("tag", a.tagDao().count(), b.tagDao().count())
        same("record_tag", a.recordTagDao().count(), b.recordTagDao().count())
        same("custom_rule", a.customRuleDao().count(), b.customRuleDao().count())
        same("search_history", a.searchHistoryDao().count(), b.searchHistoryDao().count())
        same("clean_history", a.cleanHistoryDao().count(), b.cleanHistoryDao().count())
    }

    private fun dbFiles(name: String): List<File> = listOf(
        context.getDatabasePath(name),
        context.getDatabasePath("$name-wal"),
        context.getDatabasePath("$name-shm"),
        context.getDatabasePath("$name-journal"),
    )

    private fun deleteMigratingFiles() {
        dbFiles(AppDatabase.MIGRATING_NAME).forEach { if (it.exists()) it.delete() }
    }

    private fun deleteMainFiles() {
        dbFiles(AppDatabase.DB_NAME).forEach { if (it.exists()) it.delete() }
    }

    private fun renameMigratingToMain() {
        for (suffix in listOf("", "-wal", "-shm", "-journal")) {
            val from = context.getDatabasePath(AppDatabase.MIGRATING_NAME + suffix)
            if (from.exists()) {
                val to = context.getDatabasePath(AppDatabase.DB_NAME + suffix)
                check(from.renameTo(to)) { "无法把迁移库换名：${from.name}" }
            }
        }
    }

    private fun backupRoot(): File = File(context.noBackupFilesDir, "db-backup")

    /** 迁移前把主库文件整套复制到 db-backup/<时间戳>/，最多保留最近 KEEP_BACKUPS 份。返回这次建的备份目录。 */
    private fun backupMainFiles(): File {
        val root = backupRoot().apply { mkdirs() }
        val stamp = File(root, System.currentTimeMillis().toString())
        check(stamp.mkdir()) { "无法创建迁移备份目录" }
        for (f in dbFiles(AppDatabase.DB_NAME)) {
            if (f.exists()) f.copyTo(File(stamp, f.name), overwrite = false)
        }
        pruneBackups()
        return stamp
    }

    private fun pruneBackups() {
        val kept = listBackups().take(KEEP_BACKUPS)
        listBackups().forEach { if (it !in kept) it.deleteRecursively() }
    }

    private fun listBackups(): List<File> =
        backupRoot().listFiles { f -> f.isDirectory }?.sortedByDescending { it.name } ?: emptyList()

    private fun countBackups(): Int = listBackups().size

    /** 把指定备份目录里的文件拷回主库位置（先删掉现有主库文件） */
    private fun restoreFrom(dir: File) {
        deleteMainFiles()
        for (f in dir.listFiles().orEmpty()) {
            f.copyTo(context.getDatabasePath(f.name), overwrite = true)
        }
    }

    companion object {
        private const val KEEP_BACKUPS = 3
    }
}
