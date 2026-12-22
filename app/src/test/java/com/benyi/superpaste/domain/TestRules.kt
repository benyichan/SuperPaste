package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleTiming
import com.benyi.superpaste.domain.model.RuleType

/** 测试里快速造规则 */
fun rule(
    match: String,
    type: RuleType = RuleType.DELETE,
    replace: String = "",
    regex: Boolean = false,
    scope: RuleScope = RuleScope.LINE,
    timing: RuleTiming = RuleTiming.AFTER_PRESET,
    entityTypes: Set<EntityType> = emptySet(),
    order: Int = 0,
    timeout: Long = 2000,
    name: String = "测试规则",
): CustomRule = CustomRule(
    id = "r-$order-$match",
    name = name,
    type = type,
    regex = regex,
    match = match,
    replace = replace,
    scope = scope,
    entityTypes = entityTypes,
    timing = timing,
    orderIndex = order,
    timeoutMs = timeout,
)
