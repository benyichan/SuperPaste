package com.benyi.superpaste.domain.rules

import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleType
import java.util.regex.Pattern

/** 规则编辑页保存前的校验，返回给用户看的错误列表，空列表即通过 */
object RuleValidator {

    const val MAX_NAME_LENGTH = 30

    fun validate(rule: CustomRule, sample: String? = null): List<String> {
        val errors = ArrayList<String>()
        if (rule.name.isBlank()) errors += "名称不能为空"
        if (rule.name.length > MAX_NAME_LENGTH) errors += "名称最多 $MAX_NAME_LENGTH 个字"
        if (rule.match.isEmpty()) errors += "匹配内容不能为空"
        if (rule.usesRegex()) {
            val flags = if (rule.scope == RuleScope.WHOLE_TEXT) Pattern.MULTILINE else 0
            SafeRegex.compileError(rule.match, flags)?.let { errors += "正则有误：$it" }
        }
        if (errors.isEmpty() && !sample.isNullOrBlank()) {
            RuleRunner.tryRun(rule, sample)?.let { errors += it }
        }
        if (rule.type == RuleType.EXTRACT && !rule.usesRegex() && rule.match.isNotEmpty()) {
            errors += "提示：字面提取会把每处匹配原样输出成一行"
        }
        return errors
    }

    /** 只判断能不能保存（「提示」类不算错误） */
    fun canSave(rule: CustomRule, sample: String? = null): Boolean =
        validate(rule, sample).none { !it.startsWith("提示") }
}
