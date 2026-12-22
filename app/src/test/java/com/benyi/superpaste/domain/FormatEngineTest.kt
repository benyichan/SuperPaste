package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatRequest
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.PresetSettings
import com.benyi.superpaste.domain.model.RecognizeSettings
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleStatus
import com.benyi.superpaste.domain.model.RuleTiming
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.model.Stages
import com.benyi.superpaste.domain.model.TabMode
import com.benyi.superpaste.domain.pipeline.FormatEngine
import com.benyi.superpaste.domain.rules.PresetIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatEngineTest {

    private val engine = FormatEngine()

    private fun lines(
        text: String,
        settings: FormatSettings = FormatSettings(),
        rules: List<com.benyi.superpaste.domain.model.CustomRule> = emptyList(),
    ): List<String> = engine.format(FormatRequest(text, settings, rules)).lines.map { it.text }

    private fun run(
        text: String,
        settings: FormatSettings = FormatSettings(),
        rules: List<com.benyi.superpaste.domain.model.CustomRule> = emptyList(),
    ) = engine.format(FormatRequest(text, settings, rules))

    @Test
    fun 默认设置下的完整清洗() {
        val out = lines("  a\u200B  b \r\n\r\n c\t d \n")
        assertEquals(listOf("a b", "c d"), out)
    }

    @Test
    fun 关闭丢弃空白行时空行保留() {
        val out = lines("a\n\nb\n", FormatSettings(PresetSettings(dropBlankLines = false)))
        assertEquals(listOf("a", "", "b", ""), out)
    }

    @Test
    fun 制表符可配置为删除() {
        assertEquals(listOf("ab"), lines("a\tb", FormatSettings(PresetSettings(tabMode = TabMode.DELETE))))
        assertEquals(listOf("a b"), lines("a\tb"))
        assertEquals(listOf("a\tb"), lines("a\tb", FormatSettings(PresetSettings(tabEnabled = false, mergeSpaces = true))))
    }

    @Test
    fun 去重行只留第一条() {
        val settings = FormatSettings(preset = PresetSettings(dedupeLines = true))
        val result = run("a\nb\na\n a ", settings)
        assertEquals(listOf("a", "b"), result.lines.map { it.text })
        assertEquals(2, result.summary.first { it.id == PresetIds.DEDUPE }.hits)
    }

    @Test
    fun 数字串前后的空格和引号都被清掉() {
        assertEquals(listOf("订单 3833204452999954661 到"), lines("订单 ' 3833204452999954661 ' 到"))
        assertEquals(listOf("订单 ' 1234 ' 到"), lines("订单 ' 1234 ' 到"))
    }

    @Test
    fun 后执行的规则覆盖前面的结果() {
        val a = rule("a", RuleType.REPLACE, replace = "b", order = 0)
        val b = rule("b", RuleType.REPLACE, replace = "c", order = 1)
        assertEquals(listOf("c"), lines("a", rules = listOf(a, b)))
        assertEquals(listOf("b"), lines("a", rules = listOf(b.copy(orderIndex = 0), a.copy(orderIndex = 1))))
    }

    @Test
    fun 执行时机_预设之前() {
        val deleteTab = rule("\t", order = 0, name = "删制表")
        val before = run("a\tb", rules = listOf(deleteTab.copy(timing = RuleTiming.BEFORE_PRESET)))
        assertEquals(listOf("ab"), before.lines.map { it.text })
        assertEquals(0, before.summary.first { it.id == PresetIds.TABS }.hits)
        assertEquals(Stages.PRE, before.summary.first { it.name == "删制表" }.stage)

        val after = run("a\tb", rules = listOf(deleteTab))
        assertEquals(listOf("a b"), after.lines.map { it.text })
        assertEquals(1, after.summary.first { it.id == PresetIds.TABS }.hits)
        assertEquals(0, after.summary.first { it.name == "删制表" }.hits)
    }

    @Test
    fun 执行时机_最后输出() {
        val prefix = rule("^", RuleType.REPLACE, replace = "> ", regex = true, timing = RuleTiming.FINAL)
        val result = run("a\nb", rules = listOf(prefix))
        assertEquals(listOf("> a", "> b"), result.lines.map { it.text })
        assertEquals(Stages.OUTPUT, result.summary.last { it.kind == com.benyi.superpaste.domain.model.RuleKind.CUSTOM }.stage)
    }

    @Test
    fun 提取类型的自定义规则_每个命中一行() {
        val extract = rule("1[3-9]\\d{9}", RuleType.EXTRACT, regex = true)
        assertEquals(listOf("13812345678", "13912345678"), lines("张三 13812345678\n李四 13912345678 x", rules = listOf(extract)))
    }

    @Test
    fun 限定识别类型的规则只动对应片段() {
        val mask = rule("\\d", RuleType.REPLACE, replace = "*", regex = true)
        val restricted = mask.copy(entityTypes = setOf(EntityType.PHONE), timing = RuleTiming.FINAL)
        val result = run("13812345678 订单 3833204452999954661", rules = listOf(restricted))
        assertEquals(listOf("***********订单3833204452999954661"), result.lines.map { it.text })
        assertEquals(Stages.RECOGNIZE, result.summary.first { it.kind == com.benyi.superpaste.domain.model.RuleKind.CUSTOM }.stage)
    }

    @Test
    fun 按选择把识别结果提取成独立行() {
        val both = FormatSettings(recognize = RecognizeSettings(extract = true, extractTypes = setOf(EntityType.PHONE, EntityType.EMAIL)))
        val result = run("张三 13812345678 邮箱 a@b.com\n没有实体的一行", both)
        assertEquals(listOf("13812345678", "a@b.com"), result.lines.map { it.text })
        assertTrue(result.extracted)
        assertTrue(result.lines.all { it.extracted })
        assertTrue(result.lines[0].hitRules.contains("手机号识别"))

        val phoneOnly = FormatSettings(recognize = RecognizeSettings(extract = true, extractTypes = setOf(EntityType.PHONE)))
        assertEquals(listOf("13812345678"), lines("张三 13812345678 邮箱 a@b.com", phoneOnly))
    }

    @Test
    fun 手机号标准化会改写输出并保留原始写法() {
        val result = run("联系 +86 138-1234-5678", FormatSettings(recognize = RecognizeSettings(phoneNormalize = true)))
        assertEquals(listOf("联系 13812345678"), result.lines.map { it.text })
        val phone = result.lines[0].entities[0]
        assertEquals("+86 138-1234-5678", phone.raw)
        assertEquals("13812345678", phone.display)
        assertTrue(result.lines[0].hitRules.contains("手机号标准化"))
    }

    @Test
    fun 规则执行超时记为失败并跳过() {
        // 大输入 + 1ms 预算确定性触发超时（JDK 24 已优化经典回溯模式，见 SafeRegexTest）
        val bad = rule("\\d+", RuleType.REPLACE, replace = "x", regex = true, timeout = 1, name = "会超时")
        val input = "a".repeat(500_000)
        val result = run(input, rules = listOf(bad))
        assertEquals(listOf(input), result.lines.map { it.text })
        assertEquals(1, result.failedCount)
        val exec = result.summary.first { it.name == "会超时" }
        assertEquals(RuleStatus.FAILED, exec.status)
        assertTrue(exec.message.contains("超时"))
    }

    @Test
    fun 执行摘要包含全部九条预设规则() {
        val summary = run("abc").summary
        val presetIds = summary.filter { it.kind == com.benyi.superpaste.domain.model.RuleKind.PRESET }.map { it.id }
        assertEquals(9, presetIds.size)
        assertEquals(RuleStatus.DISABLED, summary.first { it.id == PresetIds.DEDUPE }.status)
        assertEquals(RuleStatus.NO_MATCH, summary.first { it.id == PresetIds.UNIFY_NEWLINES }.status)
    }

    @Test
    fun 行内记录了动过它的规则() {
        val line = run("  a  b  ").lines[0]
        assertEquals("a b", line.text)
        assertTrue(line.hitRules.contains("去除行首尾空白"))
        assertTrue(line.hitRules.contains("合并连续空格"))
    }

    @Test
    fun 关闭识别后不高亮不提取() {
        val off = FormatSettings(recognize = RecognizeSettings(enabled = false, extract = true))
        val result = run("张三 13812345678", off)
        // 「删除数字串前后空格」是独立预设，与识别开关无关，照常生效
        assertEquals(listOf("张三13812345678"), result.lines.map { it.text })
        assertTrue(result.lines[0].entities.isEmpty())
        assertEquals(0, result.entityTotal)
    }

    @Test
    fun 大文本分块处理结果正确且进度走到一百() {
        val text = (1..5000).joinToString("\n") { "行 $it  13812345678" }
        val progress = ArrayList<Int>()
        val result = engine.format(FormatRequest(text), onProgress = { progress += it })
        assertEquals(5000, result.lines.size)
        assertEquals("行 5000 13812345678", result.lines.last().text)
        assertEquals(100, progress.last())
        assertEquals(progress.sorted(), progress)
        assertEquals(5000, result.entityCounts[EntityType.PHONE])
    }

    @Test
    fun 调用方可以通过检查点中断() {
        var calls = 0
        val e = org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            engine.format(
                FormatRequest("a\nb\nc"),
                onProgress = {},
                checkpoint = {
                    calls++
                    if (calls > 1) throw IllegalStateException("取消")
                },
            )
        }
        assertEquals("取消", e.message)
    }

    @Test
    fun 全文规则改变行数后_新行记为该规则所动() {
        val join = rule("\\n", RuleType.REPLACE, replace = " ", regex = true, scope = RuleScope.WHOLE_TEXT, name = "合并成一行")
        val result = run("a\nb", rules = listOf(join))
        assertEquals(listOf("a b"), result.lines.map { it.text })
        assertTrue(result.lines[0].hitRules.contains("合并成一行"))
    }
}
