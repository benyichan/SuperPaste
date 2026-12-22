package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatRequest
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.RecognizeSettings
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.pipeline.FormatEngine
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 实体提取开关开着时，自定义「提取」规则产出的非实体行（如邀请码、订单号）也要保留。
 * 这些不是标准实体，不能被实体提取阶段当成「没有实体」过滤掉。
 */
class RuleExtractSurvivesEntityExtractTest {

    private val text = "订单 A1B2C3\nhttps://example.com/join"

    private val rule = CustomRule(
        id = "code", name = "提取码", type = RuleType.EXTRACT,
        regex = true, match = "订单\\s*([A-Za-z0-9]+)",
    )

    private fun settings(extractTypes: Set<EntityType>) = FormatSettings(
        recognize = RecognizeSettings(enabled = true, extract = true, extractTypes = extractTypes),
    )

    @Test
    fun 只提取手机号时仍保留规则提取的码() {
        val out = FormatEngine().format(FormatRequest(text, settings(setOf(EntityType.PHONE)), listOf(rule)))
        assertTrue("规则提取的 A1B2C3 应保留，实际：${out.lines.map { it.text }}", out.lines.any { it.text == "A1B2C3" })
    }

    @Test
    fun 提取全部实体时也保留规则提取的码() {
        val out = FormatEngine().format(FormatRequest(text, settings(EntityType.ALL), listOf(rule)))
        assertTrue(out.lines.any { it.text == "A1B2C3" })
    }

    @Test
    fun 完整原文能同时提取邀请码与网址() {
        val full = "欢迎体验。在加入后的 48 小时内通过“设置”兑现邀请码，即可获得奖励。\n\n邀请码：ABC123XY\nhttps://example.com/join"
        val inviteRule = CustomRule(
            id = "code", name = "提取邀请码", type = RuleType.EXTRACT,
            regex = true, match = "(?:邀请码|验证码)\\s*[:：]\\s*([A-Za-z0-9_-]+)",
        )
        val out = FormatEngine().format(FormatRequest(full, settings(EntityType.ALL), listOf(inviteRule)))
        val texts = out.lines.map { it.text }
        assertTrue("应提取出 ABC123XY，实际：$texts", texts.any { it == "ABC123XY" })
        assertTrue("网址也应被识别出来，实际：$texts", texts.any { it.contains("example.com/join") })
    }
}
