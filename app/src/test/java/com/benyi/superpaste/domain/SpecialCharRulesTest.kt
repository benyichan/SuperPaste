package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.rules.SpecialCharRules
import org.junit.Assert.assertEquals
import org.junit.Test

class SpecialCharRulesTest {

    private val min = 5

    @Test
    fun 删除数字串前后空格() {
        val (out, hits) = SpecialCharRules.trimSpacesAroundDigits("订单  3833204452999954661  已发", min)
        assertEquals("订单3833204452999954661已发", out)
        assertEquals(1, hits)
    }

    @Test
    fun 两侧紧邻数字时不动_避免把两个数字粘起来() {
        val (out, hits) = SpecialCharRules.trimSpacesAroundDigits("138 12345", min)
        assertEquals("138 12345", out)
        assertEquals(0, hits)
    }

    @Test
    fun 分隔书写的手机号各段不足位数_保持原样() {
        val (out, hits) = SpecialCharRules.trimSpacesAroundDigits("138 1234 5678", min)
        assertEquals("138 1234 5678", out)
        assertEquals(0, hits)
    }

    @Test
    fun 不足位数的数字不处理() {
        assertEquals(0, SpecialCharRules.trimSpacesAroundDigits("a 1234 b", min).second)
    }

    @Test
    fun 小数和千分位数值不算数字串() {
        assertEquals(0, SpecialCharRules.trimSpacesAroundDigits("num  12345.67  x", min).second)
        assertEquals(0, SpecialCharRules.trimSpacesAroundDigits("金额 1,234,567 元", min).second)
        assertEquals(listOf(6 until 11), SpecialCharRules.findDigitStrings("1,234 12345 999", min))
    }

    @Test
    fun 删除数字串前后引号_英文引号() {
        val (out, hits) = SpecialCharRules.stripQuotesAroundDigits("'3833204452999954661'", min)
        assertEquals("3833204452999954661", out)
        assertEquals(1, hits)
    }

    @Test
    fun 删除数字串前后引号_中文引号() {
        val (out, hits) = SpecialCharRules.stripQuotesAroundDigits("“20261221”", min)
        assertEquals("20261221", out)
        assertEquals(1, hits)
    }

    @Test
    fun 多个数字串各自处理() {
        val (out, hits) = SpecialCharRules.stripQuotesAroundDigits("id='12345', n=67890", min)
        assertEquals("id=12345, n=67890", out)
        assertEquals(1, hits)
    }

    @Test
    fun 不足位数的引号数字不处理() {
        val (out, hits) = SpecialCharRules.stripQuotesAroundDigits("'1234'", min)
        assertEquals("'1234'", out)
        assertEquals(0, hits)
    }
}
