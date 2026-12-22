package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.FormatRequest
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.pipeline.FormatEngine
import com.benyi.superpaste.domain.rules.RegexHeuristics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 粘进来的正则即使没开高级模式，也应自动识别并按正则执行 */
class RegexHeuristicsTest {

    private val pattern = "(?:邀请码|验证码)\\s*[:：]\\s*([A-Za-z0-9_-]+)"
    private val sample = "请填验证码：AB12_CD\n邀请码：XY99"

    @Test
    fun 识别常见正则语法() {
        assertTrue(RegexHeuristics.isLikelyRegex("\\s+"))
        assertTrue(RegexHeuristics.isLikelyRegex("(?:a|b)\\d+"))
        assertTrue(RegexHeuristics.isLikelyRegex("[A-Za-z0-9_-]+"))
        assertTrue(RegexHeuristics.isLikelyRegex("^abc$"))
        assertFalse(RegexHeuristics.isLikelyRegex("普通文本"))
    }

    @Test
    fun 捕获组识别() {
        assertTrue(RegexHeuristics.hasCaptureGroup(pattern))
        assertFalse(RegexHeuristics.hasCaptureGroup("(?:a|b)text"))
        assertFalse(RegexHeuristics.hasCaptureGroup("(?=abc)"))
    }

    @Test
    fun 没开高级模式仍按正则提取() {
        // regex = false，但匹配内容带正则语法，流水线应自动按正则处理
        val rule = CustomRule(
            id = "code", name = "提取码", type = RuleType.EXTRACT,
            regex = false, match = pattern,
        )
        val out = FormatEngine().format(FormatRequest(sample, FormatSettings(), listOf(rule)))
        assertEquals(listOf("AB12_CD", "XY99"), out.lines.map { it.text })
    }
}
