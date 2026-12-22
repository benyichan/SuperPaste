package com.benyi.superpaste.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.benyi.superpaste.data.db.entity.CleanHistoryEntity
import com.benyi.superpaste.data.db.entity.CustomRuleEntity
import com.benyi.superpaste.data.db.entity.RecordEntity
import com.benyi.superpaste.data.db.entity.RecordTagEntity
import com.benyi.superpaste.data.db.entity.SearchHistoryEntity
import com.benyi.superpaste.data.db.entity.SourceTextEntity
import com.benyi.superpaste.data.db.entity.TagEntity
import kotlinx.coroutines.flow.Flow

/** 标签下的记录数，给筛选 chips 显示用 */
data class TagCount(
    val tagId: String,
    val n: Int,
)

@Dao
interface SourceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(source: SourceTextEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sources: List<SourceTextEntity>)

    @Query("SELECT * FROM source_text WHERE contentHash = :hash LIMIT 1")
    suspend fun byHash(hash: String): SourceTextEntity?

    @Query("SELECT * FROM source_text WHERE id = :id")
    suspend fun byId(id: String): SourceTextEntity?

    @Query("SELECT * FROM source_text")
    suspend fun all(): List<SourceTextEntity>

    @Query("SELECT COUNT(*) FROM source_text")
    suspend fun count(): Int

    /** 清掉没有任何记录引用的原文 */
    @Query("DELETE FROM source_text WHERE id NOT IN (SELECT sourceId FROM record WHERE sourceId IS NOT NULL)")
    suspend fun deleteOrphans(): Int

    @Query("DELETE FROM source_text")
    suspend fun deleteAll()
}

@Dao
interface RecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: RecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<RecordEntity>)

    @Update
    suspend fun update(record: RecordEntity)

    @Query("SELECT * FROM record WHERE id = :id")
    suspend fun byId(id: String): RecordEntity?

    @Query("SELECT * FROM record WHERE id = :id")
    fun observeById(id: String): Flow<RecordEntity?>

    @Query("SELECT * FROM record WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<RecordEntity>

    @Query("SELECT * FROM record WHERE content = :content AND deletedAt IS NULL")
    suspend fun activeByContent(content: String): List<RecordEntity>

    @Query("SELECT COUNT(*) FROM record WHERE deletedAt IS NULL")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM record WHERE deletedAt IS NOT NULL")
    fun observeTrashCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM record
        WHERE deletedAt IS NULL
          AND (:type IS NULL OR type = :type)
          AND (:tagId IS NULL OR id IN (SELECT recordId FROM record_tag WHERE tagId = :tagId))
        ORDER BY createdAt DESC, id DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun pageNewestFirst(type: String?, tagId: String?, limit: Int, offset: Int): List<RecordEntity>

    @Query(
        """
        SELECT * FROM record
        WHERE deletedAt IS NULL
          AND (:type IS NULL OR type = :type)
          AND (:tagId IS NULL OR id IN (SELECT recordId FROM record_tag WHERE tagId = :tagId))
        ORDER BY createdAt ASC, id ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun pageOldestFirst(type: String?, tagId: String?, limit: Int, offset: Int): List<RecordEntity>

    @Query(
        """
        SELECT * FROM record
        WHERE deletedAt IS NULL
          AND (:type IS NULL OR type = :type)
          AND (:tagId IS NULL OR id IN (SELECT recordId FROM record_tag WHERE tagId = :tagId))
          AND ((content LIKE '%' || :q1 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc1 || '%'))
          AND (:q2 IS NULL OR (content LIKE '%' || :q2 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc2 || '%'))
          AND (:q3 IS NULL OR (content LIKE '%' || :q3 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc3 || '%'))
        ORDER BY createdAt DESC, id DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun searchNewestFirst(
        q1: String, qc1: String, q2: String?, qc2: String?, q3: String?, qc3: String?,
        type: String?, tagId: String?, limit: Int, offset: Int,
    ): List<RecordEntity>

    @Query(
        """
        SELECT * FROM record
        WHERE deletedAt IS NULL
          AND (:type IS NULL OR type = :type)
          AND (:tagId IS NULL OR id IN (SELECT recordId FROM record_tag WHERE tagId = :tagId))
          AND ((content LIKE '%' || :q1 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc1 || '%'))
          AND (:q2 IS NULL OR (content LIKE '%' || :q2 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc2 || '%'))
          AND (:q3 IS NULL OR (content LIKE '%' || :q3 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc3 || '%'))
        ORDER BY createdAt ASC, id ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun searchOldestFirst(
        q1: String, qc1: String, q2: String?, qc2: String?, q3: String?, qc3: String?,
        type: String?, tagId: String?, limit: Int, offset: Int,
    ): List<RecordEntity>

    @Query(
        """
        SELECT COUNT(*) FROM record
        WHERE deletedAt IS NULL
          AND (:type IS NULL OR type = :type)
          AND (:tagId IS NULL OR id IN (SELECT recordId FROM record_tag WHERE tagId = :tagId))
          AND ((content LIKE '%' || :q1 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc1 || '%'))
          AND (:q2 IS NULL OR (content LIKE '%' || :q2 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc2 || '%'))
          AND (:q3 IS NULL OR (content LIKE '%' || :q3 || '%' ESCAPE '\') OR (contentCompact LIKE '%' || :qc3 || '%'))
        """,
    )
    suspend fun searchCount(
        q1: String, qc1: String, q2: String?, qc2: String?, q3: String?, qc3: String?,
        type: String?, tagId: String?,
    ): Int

    @Query("SELECT content FROM record WHERE deletedAt IS NULL")
    suspend fun activeContents(): List<String>

    @Query("DELETE FROM record")
    suspend fun deleteAll()

    @Query("UPDATE record SET deletedAt = :at WHERE id = :id AND deletedAt IS NULL")
    suspend fun moveToTrash(id: String, at: Long): Int

    @Query("UPDATE record SET deletedAt = :at WHERE id IN (:ids) AND deletedAt IS NULL")
    suspend fun moveAllToTrash(ids: List<String>, at: Long): Int

    @Query("UPDATE record SET deletedAt = :at WHERE deletedAt IS NULL")
    suspend fun moveEverythingToTrash(at: Long): Int

    @Query("UPDATE record SET deletedAt = NULL WHERE id IN (:ids) AND deletedAt IS NOT NULL")
    suspend fun restore(ids: List<String>): Int

    @Query("DELETE FROM record WHERE id IN (:ids) AND deletedAt IS NOT NULL")
    suspend fun deletePermanently(ids: List<String>): Int

    @Query("DELETE FROM record WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrash(): Int

    @Query("SELECT * FROM record WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun trashPage(limit: Int, offset: Int): List<RecordEntity>

    @Query("SELECT * FROM record WHERE deletedAt IS NOT NULL")
    suspend fun everythingInTrash(): List<RecordEntity>

    @Query("SELECT * FROM record")
    suspend fun all(): List<RecordEntity>

    @Query("SELECT COUNT(*) FROM record")
    suspend fun count(): Int

    @Query("UPDATE record SET type = :type WHERE id = :id")
    suspend fun setType(id: String, type: String)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tag ORDER BY name")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tag ORDER BY name")
    suspend fun all(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tags: List<TagEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tag: TagEntity): Long

    @Query("SELECT * FROM tag WHERE name = :name LIMIT 1")
    suspend fun byName(name: String): TagEntity?

    @Query("SELECT * FROM tag WHERE id = :id")
    suspend fun byId(id: String): TagEntity?

    @Query("UPDATE tag SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("DELETE FROM tag WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM tag")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM tag")
    suspend fun count(): Int
}

@Dao
interface RecordTagDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(links: List<RecordTagEntity>)

    @Query("DELETE FROM record_tag WHERE recordId = :recordId")
    suspend fun clearFor(recordId: String)

    @Query("DELETE FROM record_tag WHERE tagId = :tagId")
    suspend fun clearTag(tagId: String)

    @Query("DELETE FROM record_tag WHERE recordId IN (:recordIds)")
    suspend fun deleteForRecords(recordIds: List<String>)

    @Query("DELETE FROM record_tag WHERE tagId = :tagId AND recordId IN (:recordIds)")
    suspend fun deleteTagFrom(tagId: String, recordIds: List<String>)

    @Query("DELETE FROM record_tag")
    suspend fun deleteAll()

    @Query("SELECT tagId FROM record_tag WHERE recordId = :recordId")
    suspend fun tagIdsOf(recordId: String): List<String>

    @Query("SELECT tagId FROM record_tag WHERE recordId = :recordId")
    fun observeTagIds(recordId: String): Flow<List<String>>

    @Query("SELECT * FROM record_tag WHERE recordId IN (:recordIds)")
    suspend fun forRecords(recordIds: List<String>): List<RecordTagEntity>

    @Query("SELECT * FROM record_tag")
    suspend fun all(): List<RecordTagEntity>

    @Query("SELECT COUNT(*) FROM record_tag")
    suspend fun count(): Int

    @Query("SELECT tagId, COUNT(recordId) AS n FROM record_tag GROUP BY tagId")
    fun observeCounts(): Flow<List<TagCount>>
}

@Dao
interface CustomRuleDao {
    @Query("SELECT * FROM custom_rule ORDER BY orderIndex, createdAt")
    fun observeAll(): Flow<List<CustomRuleEntity>>

    @Query("SELECT * FROM custom_rule ORDER BY orderIndex, createdAt")
    suspend fun all(): List<CustomRuleEntity>

    @Query("SELECT * FROM custom_rule WHERE id = :id")
    suspend fun byId(id: String): CustomRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CustomRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<CustomRuleEntity>)

    @Query("DELETE FROM custom_rule WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM custom_rule")
    suspend fun deleteAll()

    @Query("UPDATE custom_rule SET enabled = :enabled, updatedAt = :now WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, now: Long)

    @Query("SELECT COUNT(*) FROM custom_rule")
    suspend fun count(): Int
}

@Dao
interface SearchHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SearchHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SearchHistoryEntity>)

    @Query("SELECT * FROM search_history")
    suspend fun all(): List<SearchHistoryEntity>

    @Query("SELECT * FROM search_history WHERE query = :query LIMIT 1")
    suspend fun byQuery(query: String): SearchHistoryEntity?

    @Query("SELECT * FROM search_history ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SearchHistoryEntity>>

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM search_history")
    suspend fun count(): Int

    /** 只保留最近用过的 keep 条 */
    @Query("DELETE FROM search_history WHERE id NOT IN (SELECT id FROM search_history ORDER BY updatedAt DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}

@Dao
interface CleanHistoryDao {
    @Query("SELECT * FROM clean_history ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<CleanHistoryEntity>>

    @Query("SELECT * FROM clean_history ORDER BY createdAt DESC, id DESC")
    suspend fun all(): List<CleanHistoryEntity>

    @Query("SELECT * FROM clean_history WHERE id = :id")
    suspend fun byId(id: Long): CleanHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CleanHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CleanHistoryEntity>)

    @Query("DELETE FROM clean_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM clean_history")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM clean_history")
    suspend fun count(): Int

    /** 只保留最近 keep 条 */
    @Query("DELETE FROM clean_history WHERE id NOT IN (SELECT id FROM clean_history ORDER BY createdAt DESC, id DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}
