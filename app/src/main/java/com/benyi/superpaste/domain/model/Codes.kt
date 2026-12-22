package com.benyi.superpaste.domain.model

/**
 * 枚举与稳定字符串之间的映射。
 * 落库和备份一律用这里的手写映射，不走 Enum.name()，这样混淆后也不会出错。
 */

fun RuleType.code(): String = when (this) {
    RuleType.DELETE -> "DELETE"
    RuleType.REPLACE -> "REPLACE"
    RuleType.EXTRACT -> "EXTRACT"
}

fun ruleTypeFrom(code: String?): RuleType? = when (code) {
    "DELETE" -> RuleType.DELETE
    "REPLACE" -> RuleType.REPLACE
    "EXTRACT" -> RuleType.EXTRACT
    else -> null
}

fun RuleScope.code(): String = when (this) {
    RuleScope.LINE -> "LINE"
    RuleScope.WHOLE_TEXT -> "WHOLE_TEXT"
}

fun ruleScopeFrom(code: String?): RuleScope? = when (code) {
    "LINE" -> RuleScope.LINE
    "WHOLE_TEXT" -> RuleScope.WHOLE_TEXT
    else -> null
}

fun RuleTiming.code(): String = when (this) {
    RuleTiming.BEFORE_PRESET -> "BEFORE_PRESET"
    RuleTiming.AFTER_PRESET -> "AFTER_PRESET"
    RuleTiming.FINAL -> "FINAL"
}

fun ruleTimingFrom(code: String?): RuleTiming? = when (code) {
    "BEFORE_PRESET" -> RuleTiming.BEFORE_PRESET
    "AFTER_PRESET" -> RuleTiming.AFTER_PRESET
    "FINAL" -> RuleTiming.FINAL
    else -> null
}

fun TabMode.code(): String = when (this) {
    TabMode.DELETE -> "DELETE"
    TabMode.TO_SPACE -> "TO_SPACE"
}

fun tabModeFrom(code: String?): TabMode? = when (code) {
    "DELETE" -> TabMode.DELETE
    "TO_SPACE" -> TabMode.TO_SPACE
    else -> null
}
