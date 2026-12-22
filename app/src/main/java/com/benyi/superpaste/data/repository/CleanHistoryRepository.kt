package com.benyi.superpaste.data.repository

import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.data.db.AppDatabase
import com.benyi.superpaste.data.db.dao.CleanHistoryDao
import com.benyi.superpaste.data.db.entity.CleanHistoryEntity
import com.benyi.superpaste.domain.model.FormatResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.delay

/**
 * 清洗历史仓库：每次格式化存一条，最多 [KEEP] 条，满了丢最旧的。可查看、回填、清空。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CleanHistoryRepository(private val db: () -> AppDatabase) {

    val history: Flow<List<CleanHistoryEntity>> = AppGraph.databaseSession
        .flatMapLatest { db().cleanHistoryDao().observeAll() }
        .retryWhen { _, attempt -> if (attempt < 3) { delay(150); true } else false }

    /** 存一条清洗历史，返回新条目的 id */
    suspend fun add(result: FormatResult): Long {
        val dao = db().cleanHistoryDao()
        val id = dao.insert(
            CleanHistoryEntity(
                original = result.original,
                result = result.lines.joinToString("\n") { it.text },
                lineCount = result.lines.size,
                entityTotal = result.entityTotal,
                failedCount = result.failedCount,
                createdAt = System.currentTimeMillis(),
            ),
        )
        dao.trim(KEEP)
        return id
    }

    suspend fun byId(id: Long): CleanHistoryEntity? = db().cleanHistoryDao().byId(id)

    suspend fun delete(id: Long) = db().cleanHistoryDao().delete(id)

    suspend fun clear() = db().cleanHistoryDao().clear()

    suspend fun count(): Int = db().cleanHistoryDao().count()

    companion object {
        const val KEEP = 20
    }
}
