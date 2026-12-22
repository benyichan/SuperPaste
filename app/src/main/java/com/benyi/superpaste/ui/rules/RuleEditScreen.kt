package com.benyi.superpaste.ui.rules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.domain.model.DEFAULT_RULE_TIMEOUT_MS
import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatRequest
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleTiming
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.model.code
import com.benyi.superpaste.domain.model.ruleScopeFrom
import com.benyi.superpaste.domain.model.ruleTimingFrom
import com.benyi.superpaste.domain.model.ruleTypeFrom
import com.benyi.superpaste.domain.pipeline.FormatEngine
import com.benyi.superpaste.domain.rules.RegexHeuristics
import com.benyi.superpaste.domain.rules.RuleValidator
import com.benyi.superpaste.domain.rules.usesRegex
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.ConfirmDialog
import com.benyi.superpaste.ui.components.FilterChip
import com.benyi.superpaste.ui.components.FormTextField
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.InsetSurface
import com.benyi.superpaste.ui.components.SectionTitle
import com.benyi.superpaste.ui.components.SwitchRow
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.RulesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** 规则的新增与编辑：全部字段、实时校验、样例前后对比 */
@Composable
fun RuleEditScreen(ruleId: String?, onClose: () -> Unit) {
    val vm: RulesViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val c = LocalAcrylicColors.current

    var name by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(RuleType.DELETE.code()) }
    var regex by rememberSaveable { mutableStateOf(false) }
    var match by rememberSaveable { mutableStateOf("") }
    var replace by rememberSaveable { mutableStateOf("") }
    var ruleScope by rememberSaveable { mutableStateOf(RuleScope.LINE.code()) }
    var entityTypes by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var timing by rememberSaveable { mutableStateOf(RuleTiming.AFTER_PRESET.code()) }
    var timeoutMs by rememberSaveable { mutableStateOf(DEFAULT_RULE_TIMEOUT_MS.toString()) }
    var enabled by rememberSaveable { mutableStateOf(true) }
    var sample by rememberSaveable { mutableStateOf(DEFAULT_SAMPLE) }

    var existing by remember { mutableStateOf<CustomRule?>(null) }
    var initialized by rememberSaveable { mutableStateOf(ruleId == null) }
    var initialSnapshot by rememberSaveable { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(ruleId) {
        if (initialized) return@LaunchedEffect
        val rule = try {
            AppGraph.rules.byId(ruleId ?: "")
        } catch (e: Exception) {
            null
        }
        if (rule == null) {
            Toasts.error("这条规则已经不存在了")
            onClose()
            return@LaunchedEffect
        }
        name = rule.name
        type = rule.type.code()
        regex = rule.regex
        match = rule.match
        replace = rule.replace
        ruleScope = rule.scope.code()
        entityTypes = ArrayList(rule.entityTypes.map { it.code })
        timing = rule.timing.code()
        timeoutMs = rule.timeoutMs.toString()
        enabled = rule.enabled
        existing = rule
        initialized = true
        initialSnapshot = snapshotOf(name, type, regex, match, replace, ruleScope, entityTypes, timing, timeoutMs, enabled)
    }

    val ruleType = ruleTypeFrom(type) ?: RuleType.DELETE
    val timeout = timeoutMs.toLongOrNull()?.coerceIn(MIN_TIMEOUT, MAX_TIMEOUT) ?: DEFAULT_RULE_TIMEOUT_MS
    // 粘进来的正则即使没开高级模式也会按正则执行，这里让界面如实反映
    val looksRegex = RegexHeuristics.isLikelyRegex(match)
    val effectiveRegex = regex || looksRegex
    val draft = CustomRule(
        id = existing?.id ?: "draft",
        name = name.trim(),
        type = ruleType,
        regex = effectiveRegex,
        match = match,
        replace = replace,
        scope = ruleScopeFrom(ruleScope) ?: RuleScope.LINE,
        entityTypes = EntityType.fromCodes(entityTypes),
        timing = ruleTimingFrom(timing) ?: RuleTiming.AFTER_PRESET,
        enabled = enabled,
        timeoutMs = timeout,
    )

    // 校验和试跑都可能跑正则，放到后台线程，结果回来再刷新
    val issues by produceState(listOf<String>(), draft, sample) {
        value = withContext(Dispatchers.Default) { RuleValidator.validate(draft, sample) }
    }
    val errors = issues.filterNot { it.startsWith("提示") }
    val hints = issues.filter { it.startsWith("提示") }
    val preview by produceState<String?>(null, draft, sample) {
        value = if (sample.isBlank() || match.isEmpty() || errors.any { it.startsWith("正则有误") }) {
            null
        } else {
            withContext(Dispatchers.Default) {
                val result = runCatching { FormatEngine().format(FormatRequest(sample, FormatSettings(), listOf(draft))) }.getOrNull()
                when {
                    result == null -> "规则在样例上执行出错"
                    result.failedCount > 0 -> result.summary.firstOrNull { it.message.isNotBlank() }?.message ?: "规则在样例上执行失败"
                    else -> result.lines.joinToString("\n") { it.text }
                }
            }
        }
    }

    val currentSnapshot = snapshotOf(name, type, regex, match, replace, ruleScope, entityTypes, timing, timeoutMs, enabled)
    val dirty = initialized && currentSnapshot != initialSnapshot

    fun requestClose() {
        if (dirty) confirmDiscard = true else onClose()
    }

    BackHandler(enabled = !saving) { requestClose() }

    fun save() {
        if (errors.isNotEmpty()) {
            Toasts.error("还有 ${errors.size} 处需要先改好")
            return
        }
        val toStore = draft.copy(id = existing?.id ?: UUID.randomUUID().toString())
        scope.launch {
            saving = true
            try {
                val stored = vm.save(toStore)
                Toasts.success(if (existing == null) "已新建规则「${stored.name}」" else "已保存规则「${stored.name}」")
                onClose()
            } catch (e: Exception) {
                Toasts.error("保存失败：${e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName}")
            } finally {
                saving = false
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除这条规则",
            message = "删除后不能恢复，清洗时不再执行它。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                confirmDelete = false
                val target = existing ?: return@ConfirmDialog
                initialSnapshot = currentSnapshot
                vm.deleteRule(target) { onClose() }
            },
            onDismiss = { confirmDelete = false },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "放弃修改",
            message = "还有没保存的修改，返回后将丢失。",
            confirmText = "放弃",
            danger = true,
            onConfirm = {
                confirmDiscard = false
                onClose()
            },
            onDismiss = { confirmDiscard = false },
        )
    }

    Column(Modifier.fillMaxSize().testTag("rule_edit_screen")) {
        AcrylicTopBar(title = if (ruleId == null) "新建规则" else "编辑规则", onBack = { requestClose() })
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlassCard {
                FormTextField(
                    value = name,
                    onValueChange = { if (it.length <= RuleValidator.MAX_NAME_LENGTH) name = it },
                    label = "名称",
                    modifier = Modifier.fillMaxWidth().testTag("rule_name"),
                    placeholder = "给这条规则起个名字",
                    isError = errors.any { it.contains("名称") },
                )
                Spacer(Modifier.height(14.dp))
                SectionTitle("类型")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RuleType.entries.forEach { t ->
                        FilterChip(
                            text = t.label,
                            selected = ruleType == t,
                            onClick = { type = t.code() },
                            modifier = Modifier.weight(1f).testTag("rule_type_${t.code()}"),
                        )
                    }
                }
                if (ruleType == RuleType.EXTRACT) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (effectiveRegex && RegexHeuristics.hasCaptureGroup(match)) {
                            "提取：每处匹配各输出成一行，只取正则第 1 个括号里的内容（你的正则已识别到捕获组）"
                        } else {
                            "提取：每处匹配各输出成一行，正则里可以用括号分组指定要留的部分"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                SwitchRow(
                    title = "高级模式（正则）",
                    subtitle = if (looksRegex) "已识别到正则语法，会按正则执行（无需手动打开）" else "关着时按字面文本匹配",
                    checked = effectiveRegex,
                    onCheckedChange = { regex = it },
                    modifier = Modifier.testTag("rule_regex"),
                    enabled = !looksRegex,
                )
                FormTextField(
                    value = match,
                    onValueChange = { match = it },
                    label = if (regex) "正则表达式" else "匹配内容",
                    modifier = Modifier.fillMaxWidth().testTag("rule_match"),
                    singleLine = !regex,
                    maxLines = 4,
                    supportingText = if (regex) "逐行模式下 ^ $ 对每一行生效；全文模式下对整段文本生效" else null,
                    isError = errors.any { it.contains("匹配") || it.contains("正则") },
                )
                if (ruleType == RuleType.REPLACE) {
                    Spacer(Modifier.height(14.dp))
                    FormTextField(
                        value = replace,
                        onValueChange = { replace = it },
                        label = "替换内容",
                        modifier = Modifier.fillMaxWidth().testTag("rule_replace"),
                        singleLine = false,
                        maxLines = 3,
                        supportingText = if (regex) "留空等于删除；可以用 \$1、\$2 引用正则里的分组" else "留空等于删除",
                    )
                }
            }

            GlassCard {
                SectionTitle("作用范围与时机")
                Spacer(Modifier.height(12.dp))
                Text("作用范围", style = MaterialTheme.typography.labelMedium, color = c.inkSecondary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RuleScope.entries.forEach { s ->
                        FilterChip(
                            text = s.label,
                            selected = draft.scope == s,
                            onClick = { ruleScope = s.code() },
                            modifier = Modifier.weight(1f).testTag("rule_scope_${s.code()}"),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("限定识别类型（可选）", style = MaterialTheme.typography.labelMedium, color = c.inkSecondary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntityType.entries.forEach { t ->
                        val on = t.code in entityTypes
                        FilterChip(
                            text = t.label,
                            selected = on,
                            onClick = {
                                entityTypes = ArrayList(entityTypes.toMutableList().apply { if (on) remove(t.code) else add(t.code) })
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (entityTypes.isEmpty()) "不选就是整行或整段都处理" else "只处理识别出来的这些片段，并固定在实体识别之后执行",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkTertiary,
                )
                Spacer(Modifier.height(14.dp))
                Text("执行时机", style = MaterialTheme.typography.labelMedium, color = c.inkSecondary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RuleTiming.entries.forEach { t ->
                        FilterChip(
                            text = t.label,
                            selected = draft.timing == t,
                            onClick = { timing = t.code() },
                            modifier = Modifier.weight(1f).testTag("rule_timing_${t.code()}"),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(draft.timing.hint, style = MaterialTheme.typography.bodySmall, color = c.inkTertiary)
                StepperRow(
                    title = "超时",
                    subtitle = "单次执行超过这个时间就判失败并跳过",
                    value = timeout.toInt(),
                    min = MIN_TIMEOUT.toInt(),
                    max = MAX_TIMEOUT.toInt(),
                    onChange = { timeoutMs = it.toString() },
                )
                SwitchRow(title = "启用", subtitle = "关掉后保留规则但清洗时不执行", checked = enabled, onCheckedChange = { enabled = it }, modifier = Modifier.testTag("rule_enabled"))
            }

            GlassCard {
                SectionTitle("样例预览")
                Spacer(Modifier.height(10.dp))
                FormTextField(
                    value = sample,
                    onValueChange = { sample = it },
                    label = "样例文本",
                    modifier = Modifier.fillMaxWidth().testTag("rule_sample"),
                    singleLine = false,
                    maxLines = 4,
                )
                Spacer(Modifier.height(12.dp))
                Text("清洗后", style = MaterialTheme.typography.labelMedium, color = c.inkSecondary)
                Spacer(Modifier.height(6.dp))
                InsetSurface(Modifier.fillMaxWidth().testTag("rule_preview")) {
                    Text(
                        preview ?: "输入样例后这里显示结果",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (preview == null) c.inkTertiary else c.ink,
                    )
                }
                errors.forEach {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger)
                }
                hints.forEach {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = c.accentDeep)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (existing != null) {
                GlassButton(
                    "删除",
                    onClick = { confirmDelete = true },
                    enabled = !saving,
                    tint = c.danger,
                    modifier = Modifier.weight(1f).testTag("rule_delete"),
                )
            }
            GlassButton(
                if (existing == null) "保存" else "保存修改",
                onClick = { save() },
                enabled = !saving,
                icon = null,
                modifier = Modifier.weight(1f).testTag("rule_save"),
            )
        }
    }
}

private const val MIN_TIMEOUT = 100L
private const val MAX_TIMEOUT = 30_000L
private const val DEFAULT_SAMPLE = "张三 138 1234 5678，订单号：\"20261222001\""

private fun snapshotOf(vararg parts: Any?): String = parts.joinToString("\u0001") { part ->
    when (part) {
        is ArrayList<*> -> part.joinToString(",")
        else -> part.toString()
    }
}
