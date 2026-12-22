package com.benyi.superpaste.data.repository

import androidx.room.withTransaction
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.data.db.AppDatabase
import com.benyi.superpaste.data.db.Mappers
import com.benyi.superpaste.data.db.dao.CustomRuleDao
import com.benyi.superpaste.domain.model.CustomRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * 自定义规则仓库。排序用 orderIndex 从 0 连续编号，上移 / 下移 / 删除后整体重排。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RuleRepository(private val db: () -> AppDatabase) {

    val rules: Flow<List<CustomRule>> = AppGraph.databaseSession
        .flatMapLatest { db().customRuleDao().observeAll().map { list -> list.map { Mappers.ruleToDomain(it) } } }

    suspend fun all(): List<CustomRule> = db().customRuleDao().all().map { Mappers.ruleToDomain(it) }

    suspend fun byId(id: String): CustomRule? = db().customRuleDao().byId(id)?.let { Mappers.ruleToDomain(it) }

    /** 新增的规则排在最后；修改保留原来的位置 */
    suspend fun save(rule: CustomRule): CustomRule {
        val database = db()
        return database.withTransaction {
            val dao = database.customRuleDao()
            val existing = dao.all()
            val now = System.currentTimeMillis()
            val index = existing.indexOfFirst { it.id == rule.id }
            val stored = if (index >= 0) {
                rule.copy(orderIndex = existing[index].orderIndex, createdAt = existing[index].createdAt, updatedAt = now)
            } else {
                rule.copy(orderIndex = (existing.maxOfOrNull { it.orderIndex } ?: -1) + 1, createdAt = now, updatedAt = now)
            }
            dao.upsert(Mappers.ruleToEntity(stored))
            stored
        }
    }

    suspend fun delete(id: String) {
        val database = db()
        database.withTransaction {
            val dao = database.customRuleDao()
            dao.delete(id)
            writeInOrder(dao, dao.all().map { Mappers.ruleToDomain(it) })
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        db().customRuleDao().setEnabled(id, enabled, System.currentTimeMillis())
    }

    /** 上移 / 下移一位。已经到头的方向返回 false */
    suspend fun move(id: String, up: Boolean): Boolean {
        val database = db()
        return database.withTransaction {
            val dao = database.customRuleDao()
            val list = dao.all().map { Mappers.ruleToDomain(it) }.toMutableList()
            val from = list.indexOfFirst { it.id == id }
            val to = if (up) from - 1 else from + 1
            if (from < 0 || to !in list.indices) return@withTransaction false
            val item = list.removeAt(from)
            list.add(to, item)
            writeInOrder(dao, list)
            true
        }
    }

    /** 按列表顺序从 0 重新编号后整批落库。排序变化不改 updatedAt */
    private suspend fun writeInOrder(dao: CustomRuleDao, list: List<CustomRule>) {
        dao.insertAll(list.mapIndexed { i, r -> Mappers.ruleToEntity(r.copy(orderIndex = i)) })
    }
}
