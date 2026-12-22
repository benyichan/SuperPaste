package com.benyi.superpaste.data.db

import com.benyi.superpaste.data.db.entity.CustomRuleEntity
import com.benyi.superpaste.data.db.entity.SearchHistoryEntity
import com.benyi.superpaste.data.db.entity.SourceTextEntity
import com.benyi.superpaste.data.db.entity.TagEntity
import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.DEFAULT_RULE_TIMEOUT_MS
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleTiming
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.model.code
import com.benyi.superpaste.domain.model.ruleScopeFrom
import com.benyi.superpaste.domain.model.ruleTimingFrom
import com.benyi.superpaste.domain.model.ruleTypeFrom
import org.json.JSONArray
import java.util.UUID

/**
 * 数据库实体与域模型之间的互转。
 */
object Mappers {

    fun ruleToEntity(rule: CustomRule): CustomRuleEntity = CustomRuleEntity(
        id = rule.id,
        name = rule.name,
        type = rule.type.code(),
        regex = rule.regex,
        matchText = rule.match,
        replaceText = rule.replace,
        scope = rule.scope.code(),
        entityTypes = entityTypesJson(rule.entityTypes),
        timing = rule.timing.code(),
        enabled = rule.enabled,
        timeoutMs = rule.timeoutMs,
        orderIndex = rule.orderIndex,
        createdAt = rule.createdAt,
        updatedAt = rule.updatedAt,
    )

    fun ruleToDomain(e: CustomRuleEntity): CustomRule = CustomRule(
        id = e.id,
        name = e.name,
        type = ruleTypeFrom(e.type) ?: RuleType.DELETE,
        regex = e.regex,
        match = e.matchText,
        replace = e.replaceText,
        scope = ruleScopeFrom(e.scope) ?: RuleScope.LINE,
        entityTypes = entityTypesOf(e.entityTypes),
        timing = ruleTimingFrom(e.timing) ?: RuleTiming.AFTER_PRESET,
        enabled = e.enabled,
        timeoutMs = if (e.timeoutMs > 0) e.timeoutMs else DEFAULT_RULE_TIMEOUT_MS,
        orderIndex = e.orderIndex,
        createdAt = e.createdAt,
        updatedAt = e.updatedAt,
    )

    fun entityTypesOf(json: String?): Set<EntityType> = EntityType.fromCodes(stringsOf(json))

    fun entityTypesJson(types: Set<EntityType>): String =
        JSONArray().also { arr -> types.forEach { arr.put(it.code) } }.toString()

    fun stringsOf(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotEmpty() && s != "null" } }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun stringsJson(items: List<String>): String = JSONArray().also { arr -> items.forEach { arr.put(it) } }.toString()

    fun newSource(content: String, hash: String, now: Long): SourceTextEntity =
        SourceTextEntity(UUID.randomUUID().toString(), content, hash, content.length, now)

    fun newTag(name: String, now: Long): TagEntity = TagEntity(UUID.randomUUID().toString(), name.trim(), now)

    fun historyItem(query: String, existingId: Long, now: Long): SearchHistoryEntity =
        SearchHistoryEntity(id = existingId, query = query, updatedAt = now)
}
