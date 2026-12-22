package com.benyi.superpaste.domain.rules

import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

/**
 * 「特殊字符清洗」阶段的两条预设规则，都围绕连续数字串：
 * - 删除数字串前后的空格
 * - 删除数字串前后的引号
 * 两边都从右往左处理，前面的下标不会错位。
 */
object SpecialCharRules {

    /** 中英文里常见的成对引号 */
    private const val QUOTE_CHARS = "'\"‘’“”「」『』＇＂"

    /** 缓存不同位数阈值对应的数字串正则；清洗流水线跑在多线程，用并发安全的 Map */
    private val digitPatterns = ConcurrentHashMap<Int, Pattern>()

    /**
     * 连续数字串的正则：
     * 至少 minLength 位；前后不能紧邻数字、小数点加数字、逗号加数字（排除 12345.67 和 1,234,567 这类数值）。
     */
    fun digitPattern(minLength: Int): Pattern {
        val length = minLength.coerceAtLeast(1)
        return digitPatterns.getOrPut(length) {
            Pattern.compile("(?<!\\d)(?<!\\d\\.)(?<!\\d,)\\d{$length,}(?!\\d)(?!\\.\\d)(?!,\\d)")
        }
    }

    /** 删除数字串前后的空格。两侧紧邻的也是数字时不删，避免把两个数字粘在一起。返回（新文本，清理过的数字串个数）。 */
    fun trimSpacesAroundDigits(text: String, minLength: Int): Pair<String, Int> {
        val m = digitPattern(minLength).matcher(text)
        val positions = ArrayList<Pair<Int, Int>>()
        while (m.find()) positions += m.start() to m.end()
        if (positions.isEmpty()) return text to 0

        val sb = StringBuilder(text)
        var cleaned = 0
        for ((start, end) in positions.asReversed()) {
            var touched = false
            // 右侧
            var r = end
            while (r < sb.length && sb[r] == ' ') r++
            if (r > end && (r >= sb.length || !sb[r].isDigit())) {
                sb.delete(end, r)
                touched = true
            }
            // 左侧
            var l = start
            while (l > 0 && sb[l - 1] == ' ') l--
            if (l < start && (l == 0 || !sb[l - 1].isDigit())) {
                sb.delete(l, start)
                touched = true
            }
            if (touched) cleaned++
        }
        return sb.toString() to cleaned
    }

    /** 删除数字串前后的引号，中英文引号都认。返回（新文本，清理过的数字串个数）。 */
    fun stripQuotesAroundDigits(text: String, minLength: Int): Pair<String, Int> {
        val m = digitPattern(minLength).matcher(text)
        val positions = ArrayList<Pair<Int, Int>>()
        while (m.find()) positions += m.start() to m.end()
        if (positions.isEmpty()) return text to 0

        val sb = StringBuilder(text)
        var cleaned = 0
        for ((start, end) in positions.asReversed()) {
            var r = end
            while (r < sb.length && sb[r] in QUOTE_CHARS) r++
            var l = start
            while (l > 0 && sb[l - 1] in QUOTE_CHARS) l--
            if (r > end || l < start) {
                if (r > end) sb.delete(end, r)
                if (l < start) sb.delete(l, start)
                cleaned++
            }
        }
        return sb.toString() to cleaned
    }

    /** 给测试与规则页用：看某段文本里数字串的位置 */
    fun findDigitStrings(text: String, minLength: Int): List<IntRange> {
        val m = digitPattern(minLength).matcher(text)
        val out = ArrayList<IntRange>()
        while (m.find()) out += m.start() until m.end()
        return out
    }
}
