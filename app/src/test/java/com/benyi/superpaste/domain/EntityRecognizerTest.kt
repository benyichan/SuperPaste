package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.RecognizeSettings
import com.benyi.superpaste.domain.recognize.EntityRecognizer
import com.benyi.superpaste.domain.recognize.PhoneNormalizer
import com.benyi.superpaste.domain.rules.RecognizeNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityRecognizerTest {

    private val recognizer = EntityRecognizer(RecognizeSettings())

    private fun types(text: String, r: EntityRecognizer = recognizer) = r.recognize(text).map { it.type }

    @Test
    fun 中国大陆手机号的常见写法() {
        assertEquals(listOf(EntityType.PHONE), types("13812345678"))
        assertEquals(listOf(EntityType.PHONE), types("+86 138 1234 5678"))
        assertEquals(listOf(EntityType.PHONE), types("138-1234-5678"))
        assertEquals(listOf(EntityType.PHONE), types("电话：86 13812345678。"))
    }

    @Test
    fun 不是手机号的数字串() {
        assertEquals(listOf(EntityType.DIGITS), types("138123456789"))
        assertEquals(listOf(EntityType.DIGITS), types("12345678901"))
        assertEquals(listOf(EntityType.DIGITS), types("3833204452999954661"))
    }

    @Test
    fun 手机号里的数字不会被重复算成数字串() {
        val found = recognizer.recognize("13812345678")
        assertEquals(1, found.size)
        assertEquals("13812345678", found[0].raw)
        assertEquals(0, found[0].start)
        assertEquals(11, found[0].end)
        assertEquals(RecognizeNames.PHONE, found[0].ruleName)
    }

    @Test
    fun 邮箱_网址_日期() {
        assertEquals(listOf(EntityType.EMAIL), types("联系 zhang.san@example.com 请"))
        assertEquals(listOf(EntityType.URL), types("见 https://example.com/shop?id=1。"))
        assertEquals("https://example.com/shop?id=1", recognizer.recognize("见 https://example.com/shop?id=1。")[0].raw)
        assertEquals(listOf(EntityType.URL), types("www.example.com,"))
        assertEquals(listOf(EntityType.URL), types("（https://example.com/a）"))
        assertEquals(listOf("https://example.com/a_(b)"), recognizer.recognize("https://example.com/a_(b)").map { it.raw })
    }

    @Test
    fun 常见日期格式() {
        assertEquals(listOf(EntityType.DATE), types("2026-12-21"))
        assertEquals(listOf(EntityType.DATE), types("2026/12/21"))
        assertEquals(listOf(EntityType.DATE), types("2026.12.21"))
        assertEquals(listOf(EntityType.DATE), types("2026年12月21日"))
        assertEquals(listOf(EntityType.DATE), types("12月21日"))
        assertEquals("2026-12-21 18:30", recognizer.recognize("下单时间 2026-12-21 18:30 签收")[0].raw)
    }

    @Test
    fun 不合法的日期不算日期() {
        assertEquals(emptyList<EntityType>(), types("2026-13-01"))
        assertEquals(emptyList<EntityType>(), types("2026-02-30"))
        assertEquals(emptyList<EntityType>(), types("2026-12-21 25:00"))
    }

    @Test
    fun 重叠时按优先级取高者() {
        assertEquals(listOf(EntityType.EMAIL), types("13812345678@163.com"))
        assertEquals(listOf(EntityType.URL), types("https://example.com/123456"))
    }

    @Test
    fun 一行多个实体_按出现顺序返回() {
        assertEquals(
            listOf(EntityType.PHONE, EntityType.EMAIL, EntityType.DATE),
            types("张三 138 1234 5678 邮箱 a@b.com.cn 时间 2026-12-21"),
        )
    }

    @Test
    fun 数字串位数阈值可调() {
        assertEquals(emptyList<EntityType>(), types("共 123 件"))
        assertEquals(listOf(EntityType.DIGITS), EntityRecognizer(RecognizeSettings(), digitMinLength = 3).recognize("共 123 件").map { it.type })
    }

    @Test
    fun 可以关掉某类识别() {
        val noPhone = EntityRecognizer(RecognizeSettings(types = setOf(EntityType.DIGITS)))
        assertEquals(listOf(EntityType.DIGITS), types("13812345678", noPhone))
        assertEquals(emptyList<EntityType>(), EntityRecognizer(RecognizeSettings(enabled = false)).recognize("13812345678 a@b.com").map { it.type })
    }

    @Test
    fun 手机号标准化_全部子项() {
        val r = EntityRecognizer(RecognizeSettings(phoneNormalize = true))
        val e = r.recognize("联系 +86 138-1234-5678")[0]
        assertEquals("+86 138-1234-5678", e.raw)
        assertEquals("13812345678", e.display)
    }

    @Test
    fun 手机号标准化_保留前缀只去分隔符() {
        val s = RecognizeSettings(phoneNormalize = true, phoneStrip86 = false)
        assertEquals("+8613812345678", PhoneNormalizer.normalize("+86 138-1234-5678", s))
        assertEquals("+86 138-1234-5678", PhoneNormalizer.normalize("+86 138-1234-5678", RecognizeSettings(phoneNormalize = true, phoneStrip86 = false, phoneStripSpaces = false, phoneStripDashes = false)))
        assertEquals("13812345678", PhoneNormalizer.normalize("+86 138 1234 5678", RecognizeSettings(phoneNormalize = true, phoneStripDashes = false)))
    }

    @Test
    fun 实体的下标能切回原文() {
        val text = "前 13812345678 后"
        val e = recognizer.recognize(text)[0]
        assertEquals("13812345678", text.substring(e.start, e.end))
        assertTrue(e.end > e.start)
    }
}
