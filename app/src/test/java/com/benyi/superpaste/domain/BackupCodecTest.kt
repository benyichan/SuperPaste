package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.backup.BackupCodec
import com.benyi.superpaste.domain.backup.BackupData
import com.benyi.superpaste.domain.backup.BackupException
import com.benyi.superpaste.domain.backup.BackupRecord
import com.benyi.superpaste.domain.backup.BackupSource
import com.benyi.superpaste.domain.backup.BackupTag
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.PresetSettings
import com.benyi.superpaste.domain.model.RecognizeSettings
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleTiming
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.model.TabMode
import com.benyi.superpaste.domain.settings.AppSettings
import com.benyi.superpaste.domain.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private fun sample(): BackupData = BackupData(
        exportedAt = 1_700_000_000_000L,
        appVersion = "0.1.0",
        sources = listOf(BackupSource("s1", "原文\n第二行", "hash1", 1L)),
        records = listOf(
            BackupRecord("r1", "13812345678", "phone", 2L, "s1", listOf("手机号识别"), null, listOf("t1")),
            BackupRecord("r2", "在回收站", "text", 3L, null, emptyList(), 4L, emptyList()),
        ),
        tags = listOf(BackupTag("t1", "客户", 5L)),
        rules = listOf(
            rule("\\d{5,}", RuleType.REPLACE, replace = "#", regex = true, scope = RuleScope.WHOLE_TEXT).copy(
                id = "rule-1",
                name = "遮蔽数字",
                entityTypes = setOf(EntityType.DIGITS, EntityType.DATE),
                timing = RuleTiming.BEFORE_PRESET,
            ),
            rule("广告").copy(id = "rule-2", name = "去广告", enabled = false, timeoutMs = 999, orderIndex = 7),
        ),
        settings = AppSettings(
            format = FormatSettings(
                preset = PresetSettings(tabMode = TabMode.DELETE, dedupeLines = true, digitMinLength = 7),
                recognize = RecognizeSettings(extract = true, extractTypes = setOf(EntityType.PHONE), types = setOf(EntityType.PHONE, EntityType.EMAIL)),
            ),
            dedupeRecords = true,
            autoReadClipboard = true,
            theme = ThemeMode.DARK,
        ),
    )

    @Test
    fun 编码再解码后内容完全一致() {
        val restored = BackupCodec.decode(BackupCodec.encode(sample()))
        assertEquals(sample(), restored)
    }

    @Test
    fun 规则字段逐项还原() {
        val r = BackupCodec.decode(BackupCodec.encode(sample())).rules[0]
        assertEquals("遮蔽数字", r.name)
        assertEquals(RuleType.REPLACE, r.type)
        assertTrue(r.regex)
        assertEquals(RuleScope.WHOLE_TEXT, r.scope)
        assertEquals(RuleTiming.BEFORE_PRESET, r.timing)
        assertEquals(setOf(EntityType.DIGITS, EntityType.DATE), r.entityTypes)
    }

    @Test
    fun 不是备份文件或版本不符时给出明确错误() {
        assertThrows(BackupException::class.java) { BackupCodec.decode("随便一段文字") }
        assertThrows(BackupException::class.java) { BackupCodec.decode("{}") }
        val json = BackupCodec.encode(sample())
        val future = json.replace("\"version\":1", "\"version\":2")
        assertThrows(BackupException::class.java) { BackupCodec.decode(future) }
    }

    @Test
    fun 缺失的规则字段回落默认值() {
        val r = BackupCodec.ruleFromJson(org.json.JSONObject("""{"id":"x","match":"a"}"""))
        assertEquals("a", r!!.match)
        assertEquals(RuleType.DELETE, r.type)
        assertEquals(RuleScope.LINE, r.scope)
        assertEquals(RuleTiming.AFTER_PRESET, r.timing)
        assertTrue(r.enabled)
        assertNull(BackupCodec.ruleFromJson(org.json.JSONObject("""{"id":"","match":"a"}""")))
    }

    @Test
    fun 设置编解码往返与容错() {
        val settings = sample().settings
        assertEquals(settings, com.benyi.superpaste.domain.settings.AppSettingsCodec.fromJson(com.benyi.superpaste.domain.settings.AppSettingsCodec.toJson(settings)))
        assertEquals(AppSettings(), com.benyi.superpaste.domain.settings.AppSettingsCodec.fromJson("不是json"))
        assertEquals(AppSettings(), com.benyi.superpaste.domain.settings.AppSettingsCodec.fromJson(null))
        val clamped = com.benyi.superpaste.domain.settings.AppSettingsCodec.fromJson("""{"preset":{"digitMinLength":99},"theme":"light"}""")
        assertEquals(PresetSettings.MAX_DIGIT_MIN_LENGTH, clamped.format.preset.digitMinLength)
        assertEquals(ThemeMode.LIGHT, clamped.theme)
        assertFalse(clamped.autoReadClipboard)
        assertTrue(clamped.encryptDb)
    }
}
