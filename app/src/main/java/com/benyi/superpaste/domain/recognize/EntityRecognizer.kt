package com.benyi.superpaste.domain.recognize

import com.benyi.superpaste.domain.model.Entity
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.PresetSettings
import com.benyi.superpaste.domain.model.RecognizeSettings
import com.benyi.superpaste.domain.rules.RecognizeNames
import com.benyi.superpaste.domain.rules.SafeRegex
import com.benyi.superpaste.domain.rules.SpecialCharRules

/** 中国大陆手机号：1[3-9] 开头 11 位，允许 +86 / 86 前缀和空格、横线分隔，前后不能紧邻数字或字母 */
private val PHONE_RE = SafeRegex(
    "(?<![\\dA-Za-z])(?:\\+?86[- ]?)?1[3-9]\\d(?:[- ]?\\d{4}){2}(?![\\dA-Za-z])",
    timeoutMs = 500,
)

/** 邮箱 */
private val EMAIL_RE = SafeRegex(
    "(?<![A-Za-z0-9._%+\\-])[A-Za-z0-9._%+\\-]+@[A-Za-z0-9\\-]+(?:\\.[A-Za-z0-9\\-]+)*\\.[A-Za-z]{2,}(?![A-Za-z0-9\\-])",
    timeoutMs = 500,
)

/** 网址：http(s):// 或 www. 开头 */
private val URL_RE = SafeRegex(
    "(?<![\\w/])(?:https?://|www\\.)[^\\s<>\"'“”‘’《》【】，。；、]+",
    timeoutMs = 500,
)

/** 2026-12-21、2026/12/21、2026.12.21，可带时间 */
private val DATE_NUMERIC_RE = SafeRegex(
    "(?<![\\d.])(\\d{4})([-/.])(\\d{1,2})\\2(\\d{1,2})(?![\\d.])(?:[ T](\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?![\\d:]))?",
    timeoutMs = 500,
)

/** 2026年12月21日，可带时分 */
private const val DATE_CN_RE_TEXT =
    "(?<!\\d)(\\d{4})年(\\d{1,2})月(\\d{1,2})日(?:[ ]?(\\d{1,2})[时:](\\d{1,2})分?(?:(\\d{1,2})秒)?)?"

/** 12月21日（不带年份） */
private val DATE_MONTH_DAY_RE = SafeRegex(
    "(?<![\\d年])(\\d{1,2})月(\\d{1,2})日(?!\\d)",
    timeoutMs = 500,
)

/** 网址末尾这些标点通常属于句子 */
private const val URL_TRAILING_PUNCTUATION = ".,;:!?、。，；：！？"

/**
 * 实体识别器。对一行文本识别手机号、邮箱、网址、日期、连续数字串，重叠时按优先级取高者。
 * 优先级：邮箱 > 网址 > 手机号 > 日期 > 数字串
 */
class EntityRecognizer(
    private val settings: RecognizeSettings,
    private val digitMinLength: Int = PresetSettings.DEFAULT_DIGIT_MIN_LENGTH,
) {

    private class Candidate(
        val type: EntityType,
        val start: Int,
        val end: Int,
        val priority: Int,
        val display: String,
    )

    fun recognize(text: String): List<Entity> {
        if (!settings.enabled || text.isEmpty()) return emptyList()
        val types = settings.types
        val candidates = ArrayList<Candidate>()

        if (EntityType.EMAIL in types) {
            EMAIL_RE.use(text) { m ->
                while (m.find()) candidates += Candidate(EntityType.EMAIL, m.start(), m.end(), 0, m.group())
            }
        }
        if (EntityType.URL in types) {
            URL_RE.use(text) { m ->
                while (m.find()) {
                    var end = m.end()
                    while (end > m.start() && text[end - 1] in URL_TRAILING_PUNCTUATION) end--
                    val body = text.substring(m.start(), end)
                    // 右括号多于左括号时，多出来的属于句子
                    var trimmed = body
                    while (trimmed.endsWith(")") && trimmed.count { it == ')' } > trimmed.count { it == '(' }) {
                        trimmed = trimmed.dropLast(1)
                    }
                    if (trimmed.isNotEmpty()) {
                        candidates += Candidate(EntityType.URL, m.start(), m.start() + trimmed.length, 1, trimmed)
                    }
                }
            }
        }
        if (EntityType.PHONE in types) {
            PHONE_RE.use(text) { m ->
                while (m.find()) {
                    val raw = m.group()
                    val display = if (settings.phoneNormalize) PhoneNormalizer.normalize(raw, settings) else raw
                    candidates += Candidate(EntityType.PHONE, m.start(), m.end(), 2, display)
                }
            }
        }
        if (EntityType.DATE in types) collectDates(text, candidates)

        candidates.sortWith(compareBy<Candidate> { it.priority }.thenBy { it.start }.thenBy { -(it.end - it.start) })
        val accepted = ArrayList<Candidate>()
        for (c in candidates) {
            if (accepted.none { it.start < c.end && c.start < it.end }) accepted += c
        }
        if (EntityType.DIGITS in types) {
            val m = SpecialCharRules.digitPattern(digitMinLength).matcher(text)
            while (m.find()) {
                if (accepted.none { it.start < m.end() && m.start() < it.end }) {
                    accepted += Candidate(EntityType.DIGITS, m.start(), m.end(), 4, m.group())
                }
            }
        }
        accepted.sortBy { it.start }
        return accepted.map { c ->
            Entity(
                type = c.type,
                start = c.start,
                end = c.end,
                raw = text.substring(c.start, c.end),
                display = c.display,
                ruleName = ruleNameOf(c.type),
            )
        }
    }

    private fun collectDates(text: String, out: MutableList<Candidate>) {
        DATE_NUMERIC_RE.use(text) { m ->
            while (m.find()) {
                val month = m.group(3)?.toIntOrNull()
                val day = m.group(4)?.toIntOrNull()
                if (isValidDate(m.group(1), month, day) &&
                    isValidTime(m.group(5)?.toIntOrNull(), m.group(6)?.toIntOrNull(), m.group(7)?.toIntOrNull())
                ) {
                    out += Candidate(EntityType.DATE, m.start(), m.end(), 3, m.group())
                }
            }
        }
        SafeRegex(DATE_CN_RE_TEXT, timeoutMs = 500).use(text) { m ->
            while (m.find()) {
                val month = m.group(2)?.toIntOrNull()
                val day = m.group(3)?.toIntOrNull()
                if (isValidDate(m.group(1), month, day) &&
                    isValidTime(m.group(4)?.toIntOrNull(), m.group(5)?.toIntOrNull(), m.group(6)?.toIntOrNull())
                ) {
                    out += Candidate(EntityType.DATE, m.start(), m.end(), 3, m.group())
                }
            }
        }
        DATE_MONTH_DAY_RE.use(text) { m ->
            while (m.find()) {
                val month = m.group(1)?.toIntOrNull()
                val day = m.group(2)?.toIntOrNull()
                if (month != null && day != null && month in 1..12 && day in 1..31) {
                    out += Candidate(EntityType.DATE, m.start(), m.end(), 3, m.group())
                }
            }
        }
    }

    private fun isValidDate(yearText: String?, month: Int?, day: Int?): Boolean {
        if (month == null || day == null || month !in 1..12) return false
        val max = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            else -> if (isLeapYear(yearText?.toIntOrNull())) 29 else 28
        }
        return day in 1..max
    }

    private fun isLeapYear(year: Int?): Boolean {
        if (year == null) return false
        return year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    }

    private fun isValidTime(hour: Int?, minute: Int?, second: Int?): Boolean {
        if (hour == null) return true
        return hour in 0..23 && (minute == null || minute in 0..59) && (second == null || second in 0..59)
    }

    private fun ruleNameOf(type: EntityType): String = when (type) {
        EntityType.PHONE -> RecognizeNames.PHONE
        EntityType.EMAIL -> RecognizeNames.EMAIL
        EntityType.URL -> RecognizeNames.URL
        EntityType.DIGITS -> RecognizeNames.DIGITS
        EntityType.DATE -> RecognizeNames.DATE
    }
}

/** 手机号标准化：去 +86、去空格、去横杠，三个子项各自可开关 */
object PhoneNormalizer {
    private val PREFIX_86 = Regex("^[+＋]?86")

    fun normalize(raw: String, settings: RecognizeSettings): String {
        var out = raw
        if (settings.phoneStrip86) out = out.replace(PREFIX_86, "")
        if (settings.phoneStripSpaces) out = out.replace(" ", "")
        if (settings.phoneStripDashes) out = out.replace("-", "")
        return out
    }
}
