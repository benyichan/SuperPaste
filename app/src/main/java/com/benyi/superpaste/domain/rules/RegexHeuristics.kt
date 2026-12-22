package com.benyi.superpaste.domain.rules

import com.benyi.superpaste.domain.model.CustomRule

/**
 * 这条规则实际是否按正则执行：用户显式开了高级模式，或匹配内容带明确的正则语法特征。
 * 执行器与校验器统一用这个判定，粘来的正则不会因为忘了开高级模式而静默失效。
 */
fun CustomRule.usesRegex(): Boolean = regex || RegexHeuristics.isLikelyRegex(match)

/**
 * 正则语法启发式识别。
 *
 * 用户从别处粘来一段正则（比如 `(?:邀请码|验证码)\s*[:：]\s*([A-Za-z0-9_-]+)`），
 * 忘了打开「高级模式」时，规则会退化成字面匹配、静默失效。这里在保存和运行时兜底，
 * 只要匹配内容带着明确的正则语法特征，就按正则处理。
 *
 * 只认确定性的语法特征，避免把普通文本误判成正则。
 */
object RegexHeuristics {

    /** \s \d \w \b \S \D \W \A \Z \z 这类转义序列 */
    private val ESCAPE_CLASS = Regex("""\\[sSdDwWbBAZz]""")

    /** (?:...) 非捕获组、(?=...) (?!...) 环视、(?<=...) (?<!...) 后顾 */
    private val GROUP_PREFIX = Regex("""\(\?(?:[:=!]|<[=!])""")

    /** [abc] [^abc] 字符类 */
    private val CHAR_CLASS = Regex("""\[[^\]]*\]""")

    fun isLikelyRegex(text: String): Boolean {
        if (text.isEmpty()) return false
        if (ESCAPE_CLASS.containsMatchIn(text)) return true
        if (GROUP_PREFIX.containsMatchIn(text)) return true
        if (CHAR_CLASS.containsMatchIn(text)) return true
        if (text.contains('^') || text.contains('$')) return true
        return false
    }

    /** 有没有捕获组 `(...)`（排除 `(?:...)` 与各种 `(?...)` 断言）——有捕获组通常是想提取这一部分 */
    fun hasCaptureGroup(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            if (text[i] == '\\') {
                i += 2
                continue
            }
            if (text[i] == '(') {
                val isSpecial = i + 1 < text.length && text[i + 1] == '?'
                if (!isSpecial) return true
            }
            i++
        }
        return false
    }
}
