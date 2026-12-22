package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.normalizer.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun 各种换行写法都统一成换行符() {
        val input = "a\r\nb\rc\u000Bd\u000Ce\u0085f\u2028g\u2029h"
        val (out, hits) = TextNormalizer.unifyNewlines(input)
        assertEquals("a\nb\nc\nd\ne\nf\ng\nh", out)
        assertEquals(7, hits)
    }

    @Test
    fun 没有换行变体时不产生替换() {
        val (out, hits) = TextNormalizer.unifyNewlines("abc")
        assertEquals("abc", out)
        assertEquals(0, hits)
    }

    @Test
    fun 变体空格归一成普通空格_制表符和换行不动() {
        val (out, hits) = TextNormalizer.normalizeVariantSpaces("a\u00A0b\u3000c\u2003d")
        assertEquals("a b c d", out)
        assertEquals(3, hits)
        val (same, zero) = TextNormalizer.normalizeVariantSpaces("a\tb\nc d")
        assertEquals("a\tb\nc d", same)
        assertEquals(0, zero)
    }

    @Test
    fun 删除零宽与不可见字符() {
        val (out, hits) = TextNormalizer.removeInvisible("a\u200Bb\uFEFFc\u00ADd\u202Ee\u2800f\u0001g")
        assertEquals("abcdefg", out)
        assertEquals(6, hits)
    }

    @Test
    fun 制表符不会被当作不可见字符删掉() {
        val (out, hits) = TextNormalizer.removeInvisible("a\tb")
        assertEquals("a\tb", out)
        assertEquals(0, hits)
    }

    @Test
    fun 合并连续空格() {
        val (out, hits) = TextNormalizer.mergeSpaces("a  b   c")
        assertEquals("a b c", out)
        assertEquals(2, hits)
        val (same, zero) = TextNormalizer.mergeSpaces("a b")
        assertEquals("a b", same)
        assertEquals(0, zero)
    }
}
