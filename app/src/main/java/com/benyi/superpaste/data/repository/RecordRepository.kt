package com.benyi.superpaste.data.repository

import androidx.room.withTransaction
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.data.db.AppDatabase
import com.benyi.superpaste.data.db.Mappers
import com.benyi.superpaste.data.db.dao.RecordDao
import com.benyi.superpaste.data.db.dao.TagCount
import com.benyi.superpaste.data.db.entity.RecordEntity
import com.benyi.superpaste.data.db.entity.RecordTagEntity
import com.benyi.superpaste.data.db.entity.SearchHistoryEntity
import com.benyi.superpaste.data.db.entity.SourceTextEntity
import com.benyi.superpaste.data.db.entity.TagEntity
import com.benyi.superpaste.domain.backup.BackupData
import com.benyi.superpaste.domain.backup.BackupRecord
import com.benyi.superpaste.domain.backup.BackupSource
import com.benyi.superpaste.domain.backup.BackupTag
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.domain.model.ResultLine
import com.benyi.superpaste.domain.record.RecordClassifier
import com.benyi.superpaste.domain.search.SearchMatcher
import com.benyi.superpaste.domain.settings.AppSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.retryWhen
import java.security.MessageDigest
import java.util.UUID

/**
 * 记录仓库：记录、回收站、标签、搜索历史的读写，以及备份导出导入。
 *
 * 数据库实例会在「加密开关」切换时被换掉，所以这里不持有 AppDatabase，
 * 每次操作都通过 [db] 取当前实例；响应式查询靠 [AppGraph.databaseSession] 重新订阅。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecordRepository(private val db: () -> AppDatabase) {

    data class AddSummary(val added: Int = 0, val skipped: Int = 0)

    /** 一条记录连同它的标签 id */
    data class Row(val record: RecordEntity, val tagIds: List<String>)

    data class ImportSummary(
        val records: Int = 0,
        val skipped: Int = 0,
        val tags: Int = 0,
        val rules: Int = 0,
        val sources: Int = 0,
    )

    companion object {
        const val PAGE_SIZE = 50
        const val HISTORY_KEEP = 20

        /** SQL 里最多带几个搜索词，多出的词在内存里再筛；超过这个数时 total 计数会偏大，调用方应置空 */
        const val SQL_TERM_LIMIT = 3
    }

    private fun <T> live(query: (AppDatabase) -> Flow<T>): Flow<T> = AppGraph.databaseSession
        .flatMapLatest { query(db()) }
        // 加密开关迁移的那一瞬间库会被关闭重开，订阅正好撞上就重试一轮
        .retryWhen { _, attempt -> if (attempt < 3) { delay(150); true } else false }

    val activeCount: Flow<Int> = live { it.recordDao().observeActiveCount() }
    val trashCount: Flow<Int> = live { it.recordDao().observeTrashCount() }
    val tags: Flow<List<TagEntity>> = live { it.tagDao().observeAll() }
    val tagCounts: Flow<List<TagCount>> = live { it.recordTagDao().observeCounts() }
    val history: Flow<List<SearchHistoryEntity>> = live { it.searchHistoryDao().observeRecent(HISTORY_KEEP) }

    // ---------- 原文 ----------

    /** 确保这段原文入库（同内容只存一份），返回它的 id */
    suspend fun ensureSource(content: String): String {
        val database = db()
        val hash = sha256(content)
        database.sourceDao().byHash(hash)?.let { return it.id }
        val entity = Mappers.newSource(content, hash, System.currentTimeMillis())
        database.sourceDao().insert(entity)
        return database.sourceDao().byHash(hash)?.id ?: entity.id
    }

    suspend fun sourceById(id: String): SourceTextEntity? = db().sourceDao().byId(id)

    /** 按名字找标签 */
    suspend fun tagByName(name: String): TagEntity? = db().tagDao().byName(name.trim())

    /** 盯着一条记录：记录本身或它的标签变了都会重新发一次。记录被彻底删除后发 null */
    fun observeRecord(id: String): Flow<RecordRepository.Row?> = AppGraph.databaseSession.flatMapLatest {
        val database = db()
        combine(database.recordDao().observeById(id), database.recordTagDao().observeTagIds(id)) { record, links ->
            record?.let { Row(it, links.sorted()) }
        }
    }.retryWhen { _, attempt -> if (attempt < 3) { delay(150); true } else false }

    // ---------- 记录 ----------

    /** 这些行里，内容已经在记录库里（不含回收站）的那些。给「已存在」提示用 */
    suspend fun findDuplicates(lines: List<ResultLine>): List<String> {
        val wanted = lines.map { it.text }.filter { it.isNotBlank() }.toSet()
        if (wanted.isEmpty()) return emptyList()
        val existing = db().recordDao().activeContents().toHashSet()
        return wanted.filter { it in existing }
    }

    /**
     * 把结果行存成记录。
     * @param allowDuplicates 内容已存在时：true 照样记一条，false 跳过
     */
    suspend fun addLines(
        lines: List<ResultLine>,
        sourceText: String?,
        settings: AppSettings,
        allowDuplicates: Boolean,
        tagIds: List<String> = emptyList(),
    ): AddSummary {
        if (lines.isEmpty()) return AddSummary()
        val database = db()
        val recordDao = database.recordDao()
        val linkDao = database.recordTagDao()
        val sourceId = sourceText?.takeIf { it.isNotBlank() }?.let { ensureSource(it) }
        val recognizer = settings.format.recognize
        val digitMin = settings.format.preset.digitMinLength
        var added = 0
        var skipped = 0
        database.withTransaction {
            val existing = recordDao.activeContents().toHashSet()
            val base = System.currentTimeMillis()
            for (line in lines) {
                val content = line.text
                if (content.isBlank()) continue
                if (content in existing && !allowDuplicates) {
                    skipped++
                    continue
                }
                val entity = RecordEntity(
                    id = UUID.randomUUID().toString(),
                    content = content,
                    contentCompact = SearchMatcher.compact(content),
                    type = RecordClassifier.classify(content, recognizer, digitMin).code,
                    // 同一批里按先后顺序递增，列表排序才稳定
                    createdAt = base + added,
                    sourceId = sourceId,
                    hitRules = Mappers.stringsJson(line.hitRules),
                    deletedAt = null,
                )
                recordDao.insert(entity)
                if (tagIds.isNotEmpty()) linkDao.insertAll(tagIds.map { RecordTagEntity(entity.id, it) })
                existing += content
                added++
            }
        }
        return AddSummary(added, skipped)
    }

    suspend fun byId(id: String): Row? {
        val database = db()
        val record = database.recordDao().byId(id) ?: return null
        return Row(record, database.recordTagDao().tagIdsOf(id).sorted())
    }

    suspend fun byIds(ids: List<String>): List<Row> {
        if (ids.isEmpty()) return emptyList()
        val database = db()
        return attachTags(database, database.recordDao().byIds(ids))
    }

    suspend fun page(
        type: RecordType?,
        tagId: String?,
        oldestFirst: Boolean,
        offset: Int,
        limit: Int = PAGE_SIZE,
    ): List<Row> {
        val database = db()
        val dao = database.recordDao()
        val rows = if (oldestFirst) {
            dao.pageOldestFirst(type?.code, tagId, limit, offset)
        } else {
            dao.pageNewestFirst(type?.code, tagId, limit, offset)
        }
        return attachTags(database, rows)
    }

    suspend fun trashPage(offset: Int, limit: Int = PAGE_SIZE): List<Row> {
        val database = db()
        return attachTags(database, database.recordDao().trashPage(limit, offset))
    }

    suspend fun search(
        query: String,
        type: RecordType?,
        tagId: String?,
        oldestFirst: Boolean,
        offset: Int,
        limit: Int = PAGE_SIZE,
    ): List<Row> {
        val database = db()
        val rows = searchRows(database.recordDao(), SqlTerms(query), type, tagId, oldestFirst, limit, offset)
        // 搜索词超过三个时 SQL 只用了前三个，剩下的在内存里再筛一遍，保证与「当前结果」搜索口径一致
        val filtered = if (SearchMatcher.terms(query).size > SQL_TERM_LIMIT) {
            rows.filter { SearchMatcher.matches(it.content, it.contentCompact, query) }
        } else {
            rows
        }
        return attachTags(database, filtered)
    }

    suspend fun searchCount(query: String, type: RecordType?, tagId: String?): Int {
        val database = db()
        val terms = SqlTerms(query)
        return database.recordDao().searchCount(terms.q(0), terms.c(0), terms.qn(1), terms.cn(1), terms.qn(2), terms.cn(2), type?.code, tagId)
    }

    /** SQL 侧的搜索词：最多三个，每个词准备「原文转义版」和「只留字母数字的压缩版」 */
    private class SqlTerms(query: String) {
        private val escaped = arrayOfNulls<String>(SQL_TERM_LIMIT)
        private val compacted = arrayOfNulls<String>(SQL_TERM_LIMIT)

        init {
            SearchMatcher.terms(query).take(SQL_TERM_LIMIT).forEachIndexed { i, term ->
                escaped[i] = SearchMatcher.escapeLike(term)
                compacted[i] = SearchMatcher.compact(term).ifEmpty { null }
            }
        }

        fun q(i: Int): String = escaped[i] ?: ""
        fun c(i: Int): String = compacted[i] ?: ""
        fun qn(i: Int): String? = escaped[i]
        fun cn(i: Int): String? = compacted[i]
    }

    private suspend fun searchRows(
        dao: RecordDao,
        t: SqlTerms,
        type: RecordType?,
        tagId: String?,
        oldestFirst: Boolean,
        limit: Int,
        offset: Int,
    ): List<RecordEntity> =
        if (oldestFirst) {
            dao.searchOldestFirst(t.q(0), t.c(0), t.qn(1), t.cn(1), t.qn(2), t.cn(2), type?.code, tagId, limit, offset)
        } else {
            dao.searchNewestFirst(t.q(0), t.c(0), t.qn(1), t.cn(1), t.qn(2), t.cn(2), type?.code, tagId, limit, offset)
        }

    private suspend fun attachTags(database: AppDatabase, rows: List<RecordEntity>): List<Row> {
        if (rows.isEmpty()) return emptyList()
        val byRecord = database.recordTagDao().forRecords(rows.map { it.id }).groupBy { it.recordId }
        return rows.map { Row(it, byRecord[it.id]?.map { link -> link.tagId }?.sorted() ?: emptyList()) }
    }

    // ---------- 回收站 ----------

    /** 单条或批量删除：打上 deletedAt 进回收站。返回受影响条数 */
    suspend fun moveToTrash(ids: List<String>): Int =
        if (ids.isEmpty()) 0 else db().recordDao().moveAllToTrash(ids, System.currentTimeMillis())

    /** 一键清空：所有在用记录进回收站 */
    suspend fun moveEverythingToTrash(): Int = db().recordDao().moveEverythingToTrash(System.currentTimeMillis())

    suspend fun restore(ids: List<String>): Int = if (ids.isEmpty()) 0 else db().recordDao().restore(ids)

    /** 永久删除指定记录（回收站里的） */
    suspend fun deletePermanently(ids: List<String>): Int {
        if (ids.isEmpty()) return 0
        val database = db()
        return database.withTransaction {
            database.recordTagDao().deleteForRecords(ids)
            val n = database.recordDao().deletePermanently(ids)
            database.sourceDao().deleteOrphans()
            n
        }
    }

    /** 清空回收站。返回删掉的条数 */
    suspend fun emptyTrash(): Int {
        val database = db()
        return database.withTransaction {
            val ids = database.recordDao().everythingInTrash().map { it.id }
            if (ids.isEmpty()) return@withTransaction 0
            database.recordTagDao().deleteForRecords(ids)
            val n = database.recordDao().emptyTrash()
            database.sourceDao().deleteOrphans()
            n
        }
    }

    // ---------- 标签 ----------

    /** 取得或新建标签 */
    suspend fun ensureTag(name: String): TagEntity {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "标签名不能为空" }
        val dao = db().tagDao()
        dao.byName(trimmed)?.let { return it }
        val entity = Mappers.newTag(trimmed, System.currentTimeMillis())
        return if (dao.insert(entity) == -1L) dao.byName(trimmed) ?: entity else entity
    }

    /** 重命名标签；名字已被别的标签占用时返回 false */
    suspend fun renameTag(id: String, name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val dao = db().tagDao()
        dao.byName(trimmed)?.let { if (it.id != id) return false }
        dao.rename(id, trimmed)
        return true
    }

    suspend fun deleteTag(id: String) {
        val database = db()
        database.withTransaction {
            database.recordTagDao().clearTag(id)
            database.tagDao().delete(id)
        }
    }

    /** 这批记录里，每个标签各被多少条记录带着。给标签挑选页画勾用 */
    suspend fun tagCountsFor(recordIds: List<String>): Map<String, Int> {
        if (recordIds.isEmpty()) return emptyMap()
        return db().recordTagDao().forRecords(recordIds).groupingBy { it.tagId }.eachCount()
    }

    /** 覆盖某条记录的标签 */
    suspend fun setTags(recordId: String, tagIds: Collection<String>) {
        val database = db()
        database.withTransaction {
            database.recordTagDao().clearFor(recordId)
            if (tagIds.isNotEmpty()) database.recordTagDao().insertAll(tagIds.map { RecordTagEntity(recordId, it) })
        }
    }

    /** 给一批记录加标签（已有的不重复） */
    suspend fun addTag(recordIds: List<String>, tagId: String) {
        if (recordIds.isEmpty()) return
        db().recordTagDao().insertAll(recordIds.map { RecordTagEntity(it, tagId) })
    }

    /** 从一批记录上去掉某个标签 */
    suspend fun removeTag(recordIds: List<String>, tagId: String) {
        if (recordIds.isEmpty()) return
        db().recordTagDao().deleteTagFrom(tagId, recordIds)
    }

    /** 改一条记录的类型（详情页手动改） */
    suspend fun setType(id: String, type: RecordType) = db().recordDao().setType(id, type.code)

    // ---------- 搜索历史 ----------

    suspend fun touchHistory(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val dao = db().searchHistoryDao()
        val now = System.currentTimeMillis()
        dao.upsert(Mappers.historyItem(q, dao.byQuery(q)?.id ?: 0L, now))
        dao.trim(HISTORY_KEEP)
    }

    suspend fun removeHistory(query: String) = db().searchHistoryDao().delete(query)

    suspend fun clearHistory() = db().searchHistoryDao().clear()

    // ---------- 备份 ----------

    suspend fun exportData(appVersion: String, settings: AppSettings): BackupData {
        val database = db()
        val links = database.recordTagDao().all().groupBy { it.recordId }.mapValues { e -> e.value.map { it.tagId } }
        return BackupData(
            exportedAt = System.currentTimeMillis(),
            appVersion = appVersion,
            sources = database.sourceDao().all().map { BackupSource(it.id, it.content, it.contentHash, it.createdAt) },
            records = database.recordDao().all().map {
                BackupRecord(it.id, it.content, it.type, it.createdAt, it.sourceId, Mappers.stringsOf(it.hitRules), it.deletedAt, links[it.id] ?: emptyList())
            },
            tags = database.tagDao().all().map { BackupTag(it.id, it.name, it.createdAt) },
            rules = database.customRuleDao().all().map { Mappers.ruleToDomain(it) },
            settings = settings,
        )
    }

    /**
     * 导入备份。
     * @param overwrite true 先清空库再导入；false 合并（记录按 id 与内容去重，原文按内容去重，标签按名字合并）
     *
     * 只动数据库里的数据，不碰设置；设置由调用方决定要不要采用。
     */
    suspend fun importData(data: BackupData, overwrite: Boolean): ImportSummary {
        val database = db()
        return database.withTransaction {
            val recordDao = database.recordDao()
            val sourceDao = database.sourceDao()
            val tagDao = database.tagDao()
            val linkDao = database.recordTagDao()
            val ruleDao = database.customRuleDao()

        if (overwrite) {
            linkDao.deleteAll()
            recordDao.deleteAll()
            sourceDao.deleteAll()
            tagDao.deleteAll()
            ruleDao.deleteAll()
        }

        var sources = 0
        val usedSourceIds = sourceDao.all().map { it.id }.toHashSet()
        val sourceIdMap = HashMap<String, String>()
        for (s in data.sources) {
            val hash = sha256(s.content)
            val existing = sourceDao.byHash(hash)
            if (existing != null) {
                sourceIdMap[s.id] = existing.id
                continue
            }
            val id = if (usedSourceIds.add(s.id)) s.id else UUID.randomUUID().toString().also { usedSourceIds.add(it) }
            sourceDao.insert(SourceTextEntity(id, s.content, hash, s.content.length, s.createdAt))
            sourceIdMap[s.id] = id
            sources++
        }

        var tags = 0
        val tagByName = tagDao.all().associateBy { it.name }.toMutableMap()
        val usedTagIds = tagDao.all().map { it.id }.toHashSet()
        val tagIdMap = HashMap<String, String>()
        for (t in data.tags) {
            val name = t.name.trim()
            if (name.isEmpty()) continue
            val byName = tagByName[name]
            if (byName != null) {
                tagIdMap[t.id] = byName.id
                continue
            }
            val id = if (usedTagIds.add(t.id)) t.id else UUID.randomUUID().toString().also { usedTagIds.add(it) }
            val entity = TagEntity(id, name, t.createdAt)
            tagDao.insertAll(listOf(entity))
            tagByName[name] = entity
            tagIdMap[t.id] = id
            tags++
        }

        var records = 0
        var skipped = 0
        val usedRecordIds = recordDao.all().map { it.id }.toHashSet()
        val activeContents = recordDao.activeContents().toHashSet()
        for (r in data.records) {
            if (r.id in usedRecordIds || r.content in activeContents) {
                skipped++
                continue
            }
            val type = RecordType.fromCode(r.type) ?: RecordType.TEXT
            val entity = RecordEntity(
                id = r.id,
                content = r.content,
                contentCompact = SearchMatcher.compact(r.content),
                type = type.code,
                createdAt = r.createdAt,
                sourceId = r.sourceId?.let { sourceIdMap[it] },
                hitRules = Mappers.stringsJson(r.hitRules),
                deletedAt = r.deletedAt,
            )
            recordDao.insert(entity)
            usedRecordIds += r.id
            activeContents += r.content
            val links = r.tagIds.mapNotNull { tagIdMap[it] }.distinct().map { RecordTagEntity(r.id, it) }
            if (links.isNotEmpty()) linkDao.insertAll(links)
            records++
        }

        var rules = 0
        val usedRuleIds = ruleDao.all().map { it.id }.toHashSet()
        for (rule in data.rules) {
            if (!usedRuleIds.add(rule.id)) continue
            ruleDao.upsert(Mappers.ruleToEntity(rule))
            rules++
        }

        ImportSummary(records, skipped, tags, rules, sources)
        }
    }

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append((b.toInt() and 0xFF).toString(16).padStart(2, '0'))
        return sb.toString()
    }
}
