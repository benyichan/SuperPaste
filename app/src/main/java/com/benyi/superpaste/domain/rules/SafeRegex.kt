package com.benyi.superpaste.domain.rules

import com.benyi.superpaste.domain.model.DEFAULT_RULE_TIMEOUT_MS
import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/** 正则执行超时时抛出。流水线捕获后把该规则标记为失败并跳过。 */
class RegexTimeoutException(message: String) : RuntimeException(message)

/**
 * 带超时保护的正则。
 * Java 的正则没有原生超时，这里用「限时 CharSequence」：每次读字符都看一眼是否过了截止时间，
 * 灾难性回溯会反复读字符，所以能在预算内被打断。
 */
class SafeRegex(pattern: String, val timeoutMs: Long = DEFAULT_RULE_TIMEOUT_MS, flags: Int = 0) {

    val pattern: Pattern = Pattern.compile(pattern, flags)

    /** 在限时保护下使用 Matcher。block 内只做匹配相关的事，不要放耗时逻辑。 */
    fun <T> use(input: CharSequence, block: (Matcher) -> T): T {
        val limited = TimeLimitedCharSequence(input, System.nanoTime() + timeoutMs * 1_000_000L)
        val matcher = pattern.matcher(limited)
        try {
            return block(matcher)
        } catch (e: TimeLimitedCharSequence.TimeoutException) {
            throw RegexTimeoutException("正则执行超过 ${timeoutMs}ms")
        }
    }

    companion object {
        /** 能编译通过返回 null，否则返回给用户看的错误原因 */
        fun compileError(pattern: String, flags: Int = 0): String? {
            if (pattern.isEmpty()) return "匹配内容不能为空"
            return try {
                Pattern.compile(pattern, flags)
                null
            } catch (e: PatternSyntaxException) {
                val at = if (e.index >= 0) "（第 ${e.index + 1} 个字符附近）" else ""
                "${e.description}$at"
            }
        }
    }
}

/**
 * 限时字符序列：读字符时检查截止时间。 Matcher 的 find、match、replaceAll 都会经过这里。
 */
internal class TimeLimitedCharSequence(
    private val inner: CharSequence,
    private val deadline: Long,
) : CharSequence {

    class TimeoutException : RuntimeException()

    override val length: Int
        get() {
            check()
            return inner.length
        }

    override fun get(index: Int): Char {
        check()
        return inner[index]
    }

    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence {
        check()
        return TimeLimitedCharSequence(inner.subSequence(startIndex, endIndex), deadline)
    }

    override fun toString(): String {
        check()
        return inner.toString()
    }

    private fun check() {
        if (System.nanoTime() > deadline) throw TimeoutException()
    }
}
