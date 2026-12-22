package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.rules.RegexTimeoutException
import com.benyi.superpaste.domain.rules.RuleRunner
import com.benyi.superpaste.domain.rules.SafeRegex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeRegexTest {

    @Test
    fun 非法正则给出可读的编译错误() {
        val error = SafeRegex.compileError("(unclosed")
        assertNotNull(error)
        val empty = SafeRegex.compileError("")
        assertEquals("匹配内容不能为空", empty)
        assertNull(SafeRegex.compileError("\\d+"))
    }

    @Test
    fun 正常匹配() {
        val found = SafeRegex("\\d+").use("ab12cd") { m ->
            m.find()
            m.group()
        }
        assertEquals("12", found)
    }

    @Test
    fun 灾难性回溯在预算内被打断() {
        // JDK 24 的正则引擎已把 (a+)+$ 这类经典回溯优化成瞬时完成，桌面端无法用它们触发超时；
        // 改用「大输入 + 1ms 预算」确定性验证限时 CharSequence 会打断长时间匹配。
        // Android 的正则是另一套实现，真灾难回溯在设备上仍会发生，这道保护在设备上同样生效。
        val started = System.nanoTime()
        val e = assertThrows(RegexTimeoutException::class.java) {
            SafeRegex("\\d+", 1).use("a".repeat(500_000)) { m ->
                m.find()
            }
        }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertTrue("应在 5 秒内被打断，实际 ${elapsedMs}ms", elapsedMs < 5000)
        assertTrue(e.message!!.contains("1"))
    }

    @Test
    fun 试跑超时返回错误原因而不是抛异常() {
        val bad = rule("\\d+", type = com.benyi.superpaste.domain.model.RuleType.REPLACE, replace = "x", regex = true, timeout = 1)
        val message = RuleRunner.tryRun(bad, "a".repeat(500_000))
        assertNotNull(message)
        assertTrue(message!!.contains("超时"))
    }

    @Test
    fun 非法正则试跑返回编译错误() {
        val bad = rule("((", regex = true, scope = RuleScope.WHOLE_TEXT)
        val message = RuleRunner.tryRun(bad, "abc")
        assertNotNull(message)
    }
}
