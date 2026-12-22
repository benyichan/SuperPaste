package com.benyi.superpaste.domain.backup

import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.DEFAULT_RULE_TIMEOUT_MS
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.PresetSettings
import com.benyi.superpaste.domain.model.RecognizeSettings
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleTiming
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.model.code
import com.benyi.superpaste.domain.model.ruleScopeFrom
import com.benyi.superpaste.domain.model.ruleTimingFrom
import com.benyi.superpaste.domain.model.ruleTypeFrom
import com.benyi.superpaste.domain.settings.AppSettings
import com.benyi.superpaste.domain.settings.AppSettingsCodec
import com.benyi.superpaste.domain.settings.ThemeMode
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** 备份文件读不出来时抛出，message 直接给用户看 */
class BackupException(message: String) : Exception(message)

data class BackupSource(
    val id: String,
    val content: String,
    val contentHash: String,
    val createdAt: Long,
)

data class BackupRecord(
    val id: String,
    val content: String,
    val type: String,
    val createdAt: Long,
    val sourceId: String?,
    val hitRules: List<String>,
    val deletedAt: Long?,
    val tagIds: List<String>,
)

data class BackupTag(
    val id: String,
    val name: String,
    val createdAt: Long,
)

/** 一份完整备份 */
data class BackupData(
    val exportedAt: Long,
    val appVersion: String,
    val sources: List<BackupSource>,
    val records: List<BackupRecord>,
    val tags: List<BackupTag>,
    val rules: List<CustomRule>,
    val settings: AppSettings,
)

/**
 * 备份文件的 JSON 编解码。
 * 文件不加密时是 UTF-8 的 JSON；加密时整体密文由 BackupCrypto 处理，解开后还是这段 JSON。
 */
object BackupCodec {

    const val VERSION = 1

    fun encode(data: BackupData): String {
        val root = JSONObject()
        root.put("format", "SuperPaste-Backup")
        root.put("version", VERSION)
        root.put("exportedAt", data.exportedAt)
        root.put("appVersion", data.appVersion)
        root.put("sources", JSONArray().also { arr ->
            data.sources.forEach { s ->
                arr.put(JSONObject().put("id", s.id).put("content", s.content).put("contentHash", s.contentHash).put("createdAt", s.createdAt))
            }
        })
        root.put("records", JSONArray().also { arr ->
            data.records.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("id", r.id)
                        .put("content", r.content)
                        .put("type", r.type)
                        .put("createdAt", r.createdAt)
                        .put("sourceId", r.sourceId ?: JSONObject.NULL)
                        .put("hitRules", JSONArray(r.hitRules))
                        .put("deletedAt", r.deletedAt ?: JSONObject.NULL)
                        .put("tagIds", JSONArray(r.tagIds)),
                )
            }
        })
        root.put("tags", JSONArray().also { arr ->
            data.tags.forEach { t -> arr.put(JSONObject().put("id", t.id).put("name", t.name).put("createdAt", t.createdAt)) }
        })
        root.put("rules", JSONArray().also { arr -> data.rules.forEach { arr.put(ruleToJson(it)) } })
        root.put("settings", JSONObject(AppSettingsCodec.toJson(data.settings)))
        return root.toString()
    }

    fun decode(text: String): BackupData {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupException("文件不是有效的备份 JSON")
        }
        if (root.optString("format") != "SuperPaste-Backup") throw BackupException("这不是 SuperPaste 的备份文件")
        val version = root.optInt("version", -1)
        if (version != VERSION) throw BackupException("备份版本（$version）与当前应用不兼容")
        return try {
            val sources = root.optJSONArray("sources")?.let { a ->
                (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    BackupSource(o.getString("id"), o.optString("content"), o.optString("contentHash"), o.optLong("createdAt"))
                }
            } ?: emptyList()
            val records = root.optJSONArray("records")?.let { a ->
                (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    BackupRecord(
                        id = o.getString("id"),
                        content = o.optString("content"),
                        type = o.optString("type"),
                        createdAt = o.optLong("createdAt"),
                        sourceId = if (o.isNull("sourceId")) null else o.optString("sourceId"),
                        hitRules = strings(o.optJSONArray("hitRules")),
                        deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"),
                        tagIds = strings(o.optJSONArray("tagIds")),
                    )
                }
            } ?: emptyList()
            val tags = root.optJSONArray("tags")?.let { a ->
                (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    BackupTag(o.getString("id"), o.optString("name"), o.optLong("createdAt"))
                }
            } ?: emptyList()
            val rules = root.optJSONArray("rules")?.let { a ->
                (0 until a.length()).mapNotNull { i -> ruleFromJson(a.getJSONObject(i)) }
            } ?: emptyList()
            val settingsText = root.optJSONObject("settings")?.toString()
            BackupData(
                exportedAt = root.optLong("exportedAt"),
                appVersion = root.optString("appVersion"),
                sources = sources,
                records = records,
                tags = tags,
                rules = rules,
                settings = AppSettingsCodec.fromJson(settingsText),
            )
        } catch (e: JSONException) {
            throw BackupException("备份文件内容不完整或已损坏")
        }
    }

    fun ruleToJson(rule: CustomRule): JSONObject = JSONObject()
        .put("id", rule.id)
        .put("name", rule.name)
        .put("type", rule.type.code())
        .put("regex", rule.regex)
        .put("match", rule.match)
        .put("replace", rule.replace)
        .put("scope", rule.scope.code())
        .put("entityTypes", JSONArray().also { arr -> rule.entityTypes.forEach { arr.put(it.code) } })
        .put("timing", rule.timing.code())
        .put("enabled", rule.enabled)
        .put("timeoutMs", rule.timeoutMs)
        .put("orderIndex", rule.orderIndex)
        .put("createdAt", rule.createdAt)
        .put("updatedAt", rule.updatedAt)

    fun ruleFromJson(o: JSONObject): CustomRule? {
        val match = o.optString("match")
        val id = o.optString("id")
        if (id.isEmpty() || match.isEmpty()) return null
        return CustomRule(
            id = id,
            name = o.optString("name").ifEmpty { "未命名规则" },
            type = ruleTypeFrom(o.optString("type")) ?: RuleType.DELETE,
            regex = o.optBoolean("regex"),
            match = match,
            replace = o.optString("replace"),
            scope = ruleScopeFrom(o.optString("scope")) ?: RuleScope.LINE,
            entityTypes = EntityType.fromCodes(strings(o.optJSONArray("entityTypes"))),
            timing = ruleTimingFrom(o.optString("timing")) ?: RuleTiming.AFTER_PRESET,
            enabled = o.optBoolean("enabled", true),
            timeoutMs = o.optLong("timeoutMs", DEFAULT_RULE_TIMEOUT_MS),
            orderIndex = o.optInt("orderIndex"),
            createdAt = o.optLong("createdAt"),
            updatedAt = o.optLong("updatedAt"),
        )
    }

    private fun strings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val out = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val s = array.optString(i)
            if (s.isNotEmpty() && s != "null") out += s
        }
        return out
    }
}
