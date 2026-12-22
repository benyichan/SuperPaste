package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.search.SearchMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchMatcherTest {

    @Test
    fun 转义_like_通配符() {
        assertEquals("a\\%b\\_c\\\\d", SearchMatcher.escapeLike("a%b_c\\d"))
        assertEquals("普通", SearchMatcher.escapeLike("普通"))
    }

    @Test
    fun 压缩形式只留数字和字母() {
        assertEquals("13812345678", SearchMatcher.compact("138-1234-5678"))
        assertEquals("aB", SearchMatcher.compact("张三a@B。"))
        assertEquals("", SearchMatcher.compact("中文"))
    }

    @Test
    fun 手机号和邮箱片段匹配() {
        assertTrue(SearchMatcher.matches("138-1234-5678", "13812345678", "1381234"))
        assertTrue(SearchMatcher.matches("张三 +86 138 1234 5678", "8613812345678", "86138"))
        assertTrue(SearchMatcher.matches("zhang.san@example.com", "zhangsanexamplecom", "zhangsan"))
        assertFalse(SearchMatcher.matches("zhang.san@example.com", "zhangsanexamplecom", "qq.com"))
        assertTrue(SearchMatcher.matches("zhang.san@qq.com", "zhangsanqqcom", "QQ.com"))
        assertTrue(SearchMatcher.matches("zhang.san@qq.com", "zhangsanqqcom", "san qq"))
    }

    @Test
    fun 大小写不敏感与多词() {
        assertTrue(SearchMatcher.matches("Hello World", "HelloWorld", "hello world"))
        assertTrue(SearchMatcher.matches("Hello World", "HelloWorld", "WORLD hello"))
        assertFalse(SearchMatcher.matches("Hello World", "HelloWorld", "hello mars"))
        assertTrue(SearchMatcher.matches("任意", "任意", "   "))
    }

    @Test
    fun 高亮位置() {
        assertEquals(listOf(1 until 2, 3 until 4), SearchMatcher.highlightRanges("aXbXc", "x"))
        assertEquals(listOf(0 until 5), SearchMatcher.highlightRanges("Hello", "HELLO"))
        assertTrue(SearchMatcher.highlightRanges("abc", " ").isEmpty())
    }
}
