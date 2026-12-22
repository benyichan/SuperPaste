package com.benyi.superpaste.domain.settings

import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.PresetSettings
import com.benyi.superpaste.domain.model.RecognizeSettings
import com.benyi.superpaste.domain.model.TabMode
import com.benyi.superpaste.domain.model.code
import com.benyi.superpaste.domain.model.tabModeFrom
import com.benyi.superpaste.domain.rules.PresetIds
import org.json.JSONException
import org.json.JSONObject

/** 主题模式 */
enum class ThemeMode(val code: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromCode(code: String?): ThemeMode = when (code) {
            "light" -> LIGHT
            "dark" -> DARK
            else -> SYSTEM
        }
    }
}

/** 应用设置：规则页与设置页读写的就是这一份 */
data class AppSettings(
    val format: FormatSettings = FormatSettings(),
    /** 重复记录去重开关 */
    val dedupeRecords: Boolean = false,
    /** 自动读取剪切板，默认关 */
    val autoReadClipboard: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** 数据库加密开关，默认开 */
    val encryptDb: Boolean = true,
)

/** 页面上改设置的两个便捷写法：返回改过的副本，原对象不动 */
fun AppSettings.editPreset(block: (PresetSettings) -> PresetSettings): AppSettings =
    copy(format = format.copy(preset = block(format.preset)))

fun AppSettings.editRecognize(block: (RecognizeSettings) -> RecognizeSettings): AppSettings =
    copy(format = format.copy(recognize = block(format.recognize)))

/** 按预设规则的稳定 id 读开关 */
fun PresetSettings.isEnabled(id: String): Boolean = when (id) {
    PresetIds.UNIFY_NEWLINES -> unifyNewlines
    PresetIds.TABS -> tabEnabled
    PresetIds.INVISIBLE -> removeInvisible
    PresetIds.TRIM_LINES -> trimLines
    PresetIds.MERGE_SPACES -> mergeSpaces
    PresetIds.SPACES_DIGITS -> spacesAroundDigits
    PresetIds.QUOTES_DIGITS -> quotesAroundDigits
    PresetIds.DROP_BLANK -> dropBlankLines
    PresetIds.DEDUPE -> dedupeLines
    else -> false
}

/** 按预设规则的稳定 id 改开关；不认识的 id 原样返回 */
fun PresetSettings.withEnabled(id: String, enabled: Boolean): PresetSettings = when (id) {
    PresetIds.UNIFY_NEWLINES -> copy(unifyNewlines = enabled)
    PresetIds.TABS -> copy(tabEnabled = enabled)
    PresetIds.INVISIBLE -> copy(removeInvisible = enabled)
    PresetIds.TRIM_LINES -> copy(trimLines = enabled)
    PresetIds.MERGE_SPACES -> copy(mergeSpaces = enabled)
    PresetIds.SPACES_DIGITS -> copy(spacesAroundDigits = enabled)
    PresetIds.QUOTES_DIGITS -> copy(quotesAroundDigits = enabled)
    PresetIds.DROP_BLANK -> copy(dropBlankLines = enabled)
    PresetIds.DEDUPE -> copy(dedupeLines = enabled)
    else -> this
}

/**
 * 设置的序列化。整份设置存成一个 JSON 字符串放在 DataStore 的一个键里，
 * 读取时缺什么就用默认值，新增设置项不需要迁移。
 */
object AppSettingsCodec {

    fun toJson(settings: AppSettings): String {
        val p = settings.format.preset
        val r = settings.format.recognize
        val preset = JSONObject()
            .put("unifyNewlines", p.unifyNewlines)
            .put("tabEnabled", p.tabEnabled)
            .put("tabMode", p.tabMode.code())
            .put("removeInvisible", p.removeInvisible)
            .put("trimLines", p.trimLines)
            .put("mergeSpaces", p.mergeSpaces)
            .put("spacesAroundDigits", p.spacesAroundDigits)
            .put("quotesAroundDigits", p.quotesAroundDigits)
            .put("dropBlankLines", p.dropBlankLines)
            .put("dedupeLines", p.dedupeLines)
            .put("digitMinLength", p.digitMinLength)
        val recognize = JSONObject()
            .put("enabled", r.enabled)
            .put("types", codesOf(r.types))
            .put("extract", r.extract)
            .put("extractTypes", codesOf(r.extractTypes))
            .put("phoneNormalize", r.phoneNormalize)
            .put("phoneStrip86", r.phoneStrip86)
            .put("phoneStripSpaces", r.phoneStripSpaces)
            .put("phoneStripDashes", r.phoneStripDashes)
        return JSONObject()
            .put("v", 1)
            .put("preset", preset)
            .put("recognize", recognize)
            .put("dedupeRecords", settings.dedupeRecords)
            .put("autoReadClipboard", settings.autoReadClipboard)
            .put("theme", settings.theme.code)
            .put("encryptDb", settings.encryptDb)
            .toString()
    }

    /** 解析失败或字段缺失都回落到默认值，绝不抛异常 */
    fun fromJson(text: String?): AppSettings {
        val defaults = AppSettings()
        if (text.isNullOrBlank()) return defaults
        return try {
            val o = JSONObject(text)
            val p = o.optJSONObject("preset") ?: JSONObject()
            val r = o.optJSONObject("recognize") ?: JSONObject()
            val preset = PresetSettings(
                unifyNewlines = p.optBoolean("unifyNewlines", defaults.format.preset.unifyNewlines),
                tabEnabled = p.optBoolean("tabEnabled", defaults.format.preset.tabEnabled),
                tabMode = tabModeFrom(p.optString("tabMode")) ?: defaults.format.preset.tabMode,
                removeInvisible = p.optBoolean("removeInvisible", defaults.format.preset.removeInvisible),
                trimLines = p.optBoolean("trimLines", defaults.format.preset.trimLines),
                mergeSpaces = p.optBoolean("mergeSpaces", defaults.format.preset.mergeSpaces),
                spacesAroundDigits = p.optBoolean("spacesAroundDigits", defaults.format.preset.spacesAroundDigits),
                quotesAroundDigits = p.optBoolean("quotesAroundDigits", defaults.format.preset.quotesAroundDigits),
                dropBlankLines = p.optBoolean("dropBlankLines", defaults.format.preset.dropBlankLines),
                dedupeLines = p.optBoolean("dedupeLines", defaults.format.preset.dedupeLines),
                digitMinLength = p.optInt("digitMinLength", defaults.format.preset.digitMinLength)
                    .coerceIn(PresetSettings.MIN_DIGIT_MIN_LENGTH, PresetSettings.MAX_DIGIT_MIN_LENGTH),
            )
            val types = EntityType.fromCodes(stringsOf(r.optJSONArray("types")))
            val extractTypes = EntityType.fromCodes(stringsOf(r.optJSONArray("extractTypes")))
            val recognize = RecognizeSettings(
                enabled = r.optBoolean("enabled", defaults.format.recognize.enabled),
                types = if (types.isEmpty() && r.has("types")) emptySet() else types.ifEmpty { defaults.format.recognize.types },
                extract = r.optBoolean("extract", defaults.format.recognize.extract),
                extractTypes = if (extractTypes.isEmpty() && r.has("extractTypes")) emptySet() else extractTypes.ifEmpty { defaults.format.recognize.extractTypes },
                phoneNormalize = r.optBoolean("phoneNormalize", defaults.format.recognize.phoneNormalize),
                phoneStrip86 = r.optBoolean("phoneStrip86", defaults.format.recognize.phoneStrip86),
                phoneStripSpaces = r.optBoolean("phoneStripSpaces", defaults.format.recognize.phoneStripSpaces),
                phoneStripDashes = r.optBoolean("phoneStripDashes", defaults.format.recognize.phoneStripDashes),
            )
            AppSettings(
                format = FormatSettings(preset, recognize),
                dedupeRecords = o.optBoolean("dedupeRecords", defaults.dedupeRecords),
                autoReadClipboard = o.optBoolean("autoReadClipboard", defaults.autoReadClipboard),
                theme = ThemeMode.fromCode(o.optString("theme")),
                encryptDb = o.optBoolean("encryptDb", defaults.encryptDb),
            )
        } catch (e: JSONException) {
            defaults
        }
    }

    private fun codesOf(types: Set<EntityType>): org.json.JSONArray =
        org.json.JSONArray().also { arr -> types.forEach { arr.put(it.code) } }

    private fun stringsOf(array: org.json.JSONArray?): List<String> {
        if (array == null) return emptyList()
        val out = ArrayList<String>(array.length())
        for (i in 0 until array.length()) array.optString(i).takeIf { it.isNotEmpty() }?.let { out += it }
        return out
    }
}
