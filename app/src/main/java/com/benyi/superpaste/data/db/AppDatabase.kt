package com.benyi.superpaste.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.benyi.superpaste.data.db.dao.CleanHistoryDao
import com.benyi.superpaste.data.db.dao.CustomRuleDao
import com.benyi.superpaste.data.db.dao.RecordDao
import com.benyi.superpaste.data.db.dao.RecordTagDao
import com.benyi.superpaste.data.db.dao.SearchHistoryDao
import com.benyi.superpaste.data.db.dao.SourceDao
import com.benyi.superpaste.data.db.dao.TagDao
import com.benyi.superpaste.data.db.entity.CleanHistoryEntity
import com.benyi.superpaste.data.db.entity.CustomRuleEntity
import com.benyi.superpaste.data.db.entity.RecordEntity
import com.benyi.superpaste.data.db.entity.RecordTagEntity
import com.benyi.superpaste.data.db.entity.SearchHistoryEntity
import com.benyi.superpaste.data.db.entity.SourceTextEntity
import com.benyi.superpaste.data.db.entity.TagEntity
import com.benyi.superpaste.security.DbKeyManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.FileInputStream

/**
 * SuperPaste 数据库。
 * - 表结构快照导出到 app/schemas/，之后升版本时逐个写 MIGRATION_x_y 并在 MIGRATIONS 里登记；
 * - 不使用破坏性回退：记录要永久保存，迁移失败宁可崩溃也不能清库；
 * - 加密由 SQLCipher 提供，密钥由 DbKeyManager 交给 Android Keystore 保管。
 */
@Database(
    entities = [
        SourceTextEntity::class,
        RecordEntity::class,
        TagEntity::class,
        RecordTagEntity::class,
        CustomRuleEntity::class,
        SearchHistoryEntity::class,
        CleanHistoryEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun sourceDao(): SourceDao
    abstract fun recordDao(): RecordDao
    abstract fun tagDao(): TagDao
    abstract fun recordTagDao(): RecordTagDao
    abstract fun customRuleDao(): CustomRuleDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun cleanHistoryDao(): CleanHistoryDao

    companion object {
        const val DB_NAME = "superpaste.db"

        /** 加密开关切换时，新库先建在这个文件里，拷贝核对无误后再换名顶替主库 */
        const val MIGRATING_NAME = "superpaste-migrating.db"

        /** 明文 SQLite 文件的前 15 个字节 */
        private const val PLAIN_HEADER = "SQLite format 3"

        /** v2 新增清洗历史表。以后每升一版，在这里追加对应的 Migration。 */
        private val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        /**
         * 构建数据库实例。
         * @param encrypted true 时用 SQLCipher 打开，密钥取自 DbKeyManager；false 时用系统 SQLite
         */
        fun build(context: Context, encrypted: Boolean, name: String = DB_NAME): AppDatabase {
            val builder = Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
            if (encrypted) {
                System.loadLibrary("sqlcipher")
                builder.openHelperFactory(SupportOpenHelperFactory(DbKeyManager.getOrCreate(context)))
            }
            return builder.build()
        }

        /**
         * 读库文件的文件头，实证它是不是加密的：
         * true = 已加密，false = 明文，null = 文件还不存在。
         * 设置页的「加密状态」显示的就是这个结果。
         */
        fun isFileEncrypted(context: Context, name: String = DB_NAME): Boolean? {
            val file = context.getDatabasePath(name)
            if (!file.exists() || file.length() < PLAIN_HEADER.length) return null
            val header = ByteArray(PLAIN_HEADER.length)
            FileInputStream(file).use { it.read(header) }
            return !String(header, Charsets.US_ASCII).startsWith(PLAIN_HEADER)
        }

        /** 强制把 WAL 日志并回主文件，之后的文件拷贝、替换才完整 */
        fun checkpoint(db: RoomDatabase) {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        }
    }
}

/** v1 → v2：新增清洗历史表，既有数据不动 */
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `clean_history` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`original` TEXT NOT NULL, " +
                "`result` TEXT NOT NULL, " +
                "`lineCount` INTEGER NOT NULL, " +
                "`entityTotal` INTEGER NOT NULL, " +
                "`failedCount` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)",
        )
    }
}
