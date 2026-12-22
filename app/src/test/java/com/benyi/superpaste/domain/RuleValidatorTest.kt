package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.rules.RuleValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleValidatorTest {

    @Test
    fun 名称和匹配内容必填() {
        val r = rule("", name = " ")
        val errors = RuleValidator.validate(r)
        assertTrue(errors.any { it.contains("名称") })
        assertTrue(errors.any { it.contains("匹配内容") })
        assertFalse(RuleValidator.canSave(r))
    }

    @Test
    fun 非法正则不能保存() {
        val r = rule("((", regex = true)
        val errors = RuleValidator.validate(r)
        assertTrue(errors.any { it.startsWith("正则有误") })
        assertFalse(RuleValidator.canSave(r))
    }

    @Test
    fun 合法规则没有错误() {
        assertEquals(emptyList<String>(), RuleValidator.validate(rule("\\d+", RuleType.REPLACE, replace = "#", regex = true), "abc 123"))
        assertTrue(RuleValidator.canSave(rule("广告"), "广告 abc"))
    }

    @Test
    fun 样例上会超时的规则不能保存() {
        // 见 SafeRegexTest 的说明：JDK 24 优化了经典回溯模式，这里用大输入 + 1ms 预算确定性触发
        val r = rule("\\d+", RuleType.REPLACE, replace = "x", regex = true, timeout = 1)
        assertFalse(RuleValidator.canSave(r, "a".repeat(500_000)))
    }

    @Test
    fun 字面提取只给提示不算错误() {
        val r = rule("ab", RuleType.EXTRACT)
        val errors = RuleValidator.validate(r, "ab cd")
        assertTrue(errors.all { it.startsWith("提示") })
        assertTrue(RuleValidator.canSave(r, "ab cd"))
    }

    @Test
    fun 名称超长() {
        assertTrue(RuleValidator.validate(rule("x", name = "名".repeat(31))).any { it.contains("30") })
    }
}
