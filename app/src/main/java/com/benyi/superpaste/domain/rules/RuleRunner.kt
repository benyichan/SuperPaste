package com.benyi.superpaste.domain.rules

import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleType
import java.util.regex.Pattern

/**
 * 自定义规则的执行器。
 * 字面匹配走 indexOf，不受正则回溯影响；正则匹配一律经过 SafeRegex 的超时保护。
 */
object RuleRunner {

    /** 一次规则作用的结果。hits 是命中的处数。 */
    data class Outcome(val text: String, val hits: Int)

    /** 一处命中：下标区间和匹配到的文本 */
    data class Hit(val start: Int, val end: Int, val value: String)

    private fun matcher(rule: CustomRule): RuleMatcher = RuleMatcher(rule)

    /** 逐行作用：删除或替换 */
    fun applyToLine(rule: CustomRule, text: String): Outcome = matcher(rule).replaceAll(text)

    /** 全文作用：正则带 MULTILINE，让 ^ 和 $ 按行匹配 */
    fun applyToWhole(rule: CustomRule, text: String): Outcome = matcher(rule).replaceAll(text)

    /** 逐行提取：返回所有命中文本 */
    fun extractFromLine(rule: CustomRule, text: String): List<String> = matcher(rule).findAll(text).map { it.value }

    /** 全文提取 */
    fun extractFromWhole(rule: CustomRule, text: String): List<String> = matcher(rule).findAll(text).map { it.value }

    /**
     * 只在指定片段内作用（限定识别类型的规则）。
     * 片段从右往左处理，这样前面的下标不会因为替换而错位。
     */
    fun applyWithinSpans(rule: CustomRule, text: String, spans: List<IntRange>): Outcome {
        var out = text
        var hits = 0
        for (span in spans.sortedByDescending { it.first }) {
            val piece = text.substring(span.first, span.last + 1)
            val r = matcher(rule).replaceAll(piece)
            if (r.hits > 0) {
                hits += r.hits
                out = out.replaceRange(span.first, span.last + 1, r.text)
            }
        }
        return Outcome(out, hits)
    }

    /** 只在指定片段内提取：匹配的起点要落在片段里，匹配本身可以延伸到片段外（比如提取完整的号码） */
    fun extractWithinSpans(rule: CustomRule, text: String, spans: List<IntRange>): List<String> {
        val result = ArrayList<String>()
        val m = matcher(rule)
        for (span in spans.sortedBy { it.first }) {
            result += m.findAllIn(text, span.first, span.last + 1).map { it.value }
        }
        return result
    }

    /** 编译并试跑一次，成功返回 null，失败返回给用户看的原因 */
    fun tryRun(rule: CustomRule, sample: String): String? {
        if (rule.usesRegex()) {
            SafeRegex.compileError(rule.match, if (rule.scope == RuleScope.WHOLE_TEXT) Pattern.MULTILINE else 0)?.let { return it }
        }
        return try {
            matcher(rule).replaceAll(sample)
            null
        } catch (e: RegexTimeoutException) {
            "在样例文本上试跑超时（${rule.timeoutMs}ms），请简化表达式"
        } catch (e: Exception) {
            "试跑出错：${e.javaClass.simpleName}"
        }
    }

    private class RuleMatcher(private val rule: CustomRule) {
        private val literal: String = rule.match
        private val regex: SafeRegex? =
            if (rule.usesRegex()) SafeRegex(rule.match, rule.timeoutMs, if (rule.scope == RuleScope.WHOLE_TEXT) Pattern.MULTILINE else 0) else null

        fun findAll(text: CharSequence): List<Hit> = findAllIn(text, 0, text.length)

        /**
         * 找出起点落在 [from, until) 区间内的匹配。
         * 匹配本身允许延伸到 until 之后——限定识别类型的规则拿到的是完整实体。
         */
        fun findAllIn(text: CharSequence, from: Int, until: Int): List<Hit> {
            if (literal.isEmpty()) return emptyList()
            if (regex == null) {
                val hits = ArrayList<Hit>()
                var i = text.indexOf(literal, from)
                while (i >= 0 && i < until) {
                    hits += Hit(i, i + literal.length, literal)
                    i = text.indexOf(literal, i + literal.length)
                }
                return hits
            }
            return regex.use(text) { m ->
                m.region(from, text.length)
                val hits = ArrayList<Hit>()
                while (m.find()) {
                    if (m.start() >= until) break
                    val value = if (rule.type == RuleType.EXTRACT && m.groupCount() >= 1) m.group(1) ?: "" else m.group()
                    hits += Hit(m.start(), m.end(), value)
                }
                hits
            }
        }

        fun replaceAll(text: String): Outcome {
            if (literal.isEmpty()) return Outcome(text, 0)
            if (regex == null) {
                val hits = findAll(text)
                if (hits.isEmpty()) return Outcome(text, 0)
                val replacement = if (rule.type == RuleType.DELETE) "" else rule.replace
                return Outcome(text.replace(literal, replacement), hits.size)
            }
            return regex.use(text) { m ->
                val sb = StringBuilder()
                var n = 0
                while (m.find()) {
                    n++
                    m.appendReplacement(sb, if (rule.type == RuleType.DELETE) "" else rule.replace)
                }
                m.appendTail(sb)
                Outcome(sb.toString(), n)
            }
        }
    }
}
