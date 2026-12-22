package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.rules.RuleRunner
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleRunnerTest {

    @Test
    fun 字面删除() {
        val o = RuleRunner.applyToLine(rule("广告"), "前广告后广告")
        assertEquals("前后", o.text)
        assertEquals(2, o.hits)
    }

    @Test
    fun 字面替换不解释分组符号() {
        val o = RuleRunner.applyToLine(rule("A", RuleType.REPLACE, replace = "\$1x"), "xAy")
        assertEquals("x\$1xy", o.text)
    }

    @Test
    fun 正则替换支持分组引用() {
        val o = RuleRunner.applyToLine(rule("(\\d{3})-(\\d{4})", RuleType.REPLACE, replace = "\$1\$2", regex = true), "138-1234")
        assertEquals("1381234", o.text)
        assertEquals(1, o.hits)
    }

    @Test
    fun 正则删除() {
        val o = RuleRunner.applyToLine(rule("\\s+#\\w+", regex = true), "hi #tag there")
        assertEquals("hi there", o.text)
    }

    @Test
    fun 没有命中时原文不变() {
        val o = RuleRunner.applyToLine(rule("zzz"), "abc")
        assertEquals("abc", o.text)
        assertEquals(0, o.hits)
    }

    @Test
    fun 字面提取() {
        assertEquals(listOf("ab", "ab"), RuleRunner.extractFromLine(rule("ab", RuleType.EXTRACT), "ab cd ab"))
    }

    @Test
    fun 正则提取有分组时取第一组() {
        assertEquals(listOf("2026", "2025"), RuleRunner.extractFromLine(rule("(\\d{4})年", RuleType.EXTRACT, regex = true), "2026年和2025年"))
    }

    @Test
    fun 正则提取无分组时取整体() {
        assertEquals(listOf("12", "34"), RuleRunner.extractFromLine(rule("\\d+", RuleType.EXTRACT, regex = true), "a12b34"))
    }

    @Test
    fun 全文作用时行首行尾锚点按行匹配() {
        val whole = rule("^#", RuleType.REPLACE, replace = "", regex = true, scope = RuleScope.WHOLE_TEXT)
        assertEquals(Pair("a\nb", 2), RuleRunner.applyToWhole(whole, "#a\n#b").let { it.text to it.hits })
        val line = rule("^#", RuleType.REPLACE, replace = "", regex = true)
        // 逐行模式下同一段文本只会在开头命中一次，所以界面按行拆开再套用
        assertEquals(1, RuleRunner.applyToLine(line, "#a\n#b").hits)
    }

    @Test
    fun 全文作用允许跨行匹配() {
        val whole = rule("a\\nb", RuleType.REPLACE, replace = "X", regex = true, scope = RuleScope.WHOLE_TEXT)
        assertEquals("Xc", RuleRunner.applyToWhole(whole, "a\nbc").text)
    }

    @Test
    fun 只在指定片段内作用() {
        val r = rule("\\d", RuleType.REPLACE, replace = "X", regex = true)
        val o = RuleRunner.applyWithinSpans(r, "a123b456", listOf(1 until 4))
        assertEquals("aXXXb456", o.text)
        assertEquals(3, o.hits)
        assertEquals(listOf("456"), RuleRunner.extractWithinSpans(rule("\\d+", RuleType.EXTRACT, regex = true), "a123b456", listOf(4 until 7)))
    }
}
