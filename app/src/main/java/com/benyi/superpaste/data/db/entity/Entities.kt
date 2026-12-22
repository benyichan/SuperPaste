package com.benyi.superpaste.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一段来源原文。同一段原文拆出的多行记录只存一份，记录通过 sourceId 指向它。
 */
@Entity(tableName = "source_text", indices = [Index(value = ["contentHash"], unique = true)])
data class SourceTextEntity(
    @PrimaryKey val id: String,
    val content: String,
    val contentHash: String,
    val length: Int,
    val createdAt: Long,
)

/**
 * 一条记录。deletedAt 为空表示在用，非空表示在回收站（软删除）。
 * contentCompact 是只保留数字和字母的压缩形式，用来支持手机号、邮箱片段搜索。
 */
@Entity(
    tableName = "record",
    indices = [Index("type"), Index("deletedAt"), Index("createdAt"), Index("sourceId")],
)
data class RecordEntity(
    @PrimaryKey val id: String,
    val content: String,
    val contentCompact: String,
    /** RecordType 的 code */
    val type: String,
    val createdAt: Long,
    val sourceId: String?,
    /** JSON 数组：动过这行的规则名与命中的识别规则名 */
    val hitRules: String,
    val deletedAt: Long?,
)

@Entity(tableName = "tag", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "record_tag", primaryKeys = ["recordId", "tagId"], indices = [Index("tagId")])
data class RecordTagEntity(
    val recordId: String,
    val tagId: String,
)

/**
 * 一条自定义规则。枚举列存的是 Codes.kt 里的稳定字符串，不依赖枚举常量名。
 */
@Entity(tableName = "custom_rule")
data class CustomRuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val regex: Boolean,
    val matchText: String,
    val replaceText: String,
    val scope: String,
    /** JSON 数组：EntityType 的 code */
    val entityTypes: String,
    val timing: String,
    val enabled: Boolean,
    val timeoutMs: Long,
    val orderIndex: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "search_history", indices = [Index(value = ["query"], unique = true)])
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val query: String,
    val updatedAt: Long,
)

/**
 * 一次清洗的历史：原文 + 结果文本 + 摘要统计。最多保留 20 条，满了丢最旧的。
 */
@Entity(tableName = "clean_history")
data class CleanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 输入原文 */
    val original: String,
    /** 结果各行文本，用 \n 连接 */
    val result: String,
    /** 结果行数 */
    val lineCount: Int,
    /** 识别实体总数 */
    val entityTotal: Int,
    /** 失败规则数 */
    val failedCount: Int,
    val createdAt: Long,
)
