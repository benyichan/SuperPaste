package com.benyi.superpaste.ui.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.PresetSettings
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.model.TabMode
import com.benyi.superpaste.domain.model.code
import com.benyi.superpaste.domain.rules.PresetIds
import com.benyi.superpaste.domain.rules.Presets
import com.benyi.superpaste.domain.settings.isEnabled
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.EmptyHint
import com.benyi.superpaste.ui.components.FilterChip
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.GlassIconButton
import com.benyi.superpaste.ui.components.SectionTitle
import com.benyi.superpaste.ui.components.SwitchRow
import com.benyi.superpaste.ui.components.buttonFill
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.Overlay
import com.benyi.superpaste.vm.RootViewModel
import com.benyi.superpaste.vm.RulesViewModel

/** 规则页：九条预设的开关与选项、自定义规则的启停与排序、数字串位数 */
@Composable
fun RulesScreen(bottomPadding: PaddingValues, rootVm: RootViewModel) {
    val vm: RulesViewModel = viewModel()
    val state by vm.state.collectAsState()
    val preset = state.settings.format.preset
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("rules_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "topbar") { AcrylicTopBar(title = "规则") }
        item(key = "presets") {
            GlassCard {
                SectionTitle("预设规则")
                Spacer(Modifier.height(4.dp))
                Text("按下面的顺序执行，后执行的覆盖先执行的", style = MaterialTheme.typography.bodySmall, color = LocalAcrylicColors.current.inkSecondary)
                Presets.ALL.forEach { info ->
                    SwitchRow(
                        title = info.name,
                        subtitle = info.description,
                        checked = preset.isEnabled(info.id),
                        onCheckedChange = { vm.setPreset(info.id, it) },
                        modifier = Modifier.testTag("preset_${info.id}"),
                    )
                    if (info.id == PresetIds.TABS && preset.tabEnabled) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, bottom = 10.dp, end = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TabMode.entries.forEach { mode ->
                                FilterChip(
                                    text = mode.label,
                                    selected = preset.tabMode == mode,
                                    onClick = { vm.setTabMode(mode) },
                                    modifier = Modifier.testTag("tab_mode_${mode.code()}"),
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "custom_header") {
            GlassCard {
                SectionTitle("自定义规则", trailing = {
                    GlassButton(
                        "新增",
                        onClick = { rootVm.push(Overlay.RuleEdit(ruleId = null)) },
                        icon = Icons.Outlined.Add,
                        height = 40.dp,
                        modifier = Modifier.testTag("rule_add"),
                    )
                })
                Spacer(Modifier.height(4.dp))
                Text(
                    "列表顺序就是执行顺序，默认排在预设规则之后",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAcrylicColors.current.inkSecondary,
                )
            }
        }
        if (state.rules.isEmpty()) {
            item(key = "custom_empty") { EmptyHint("还没有自定义规则，点「新增」创建一条", icon = Icons.Filled.Add) }
        }
        state.rules.forEachIndexed { index, rule ->
            item(key = "rule_${rule.id}") {
                CustomRuleRow(
                    rule = rule,
                    isFirst = index == 0,
                    isLast = index == state.rules.lastIndex,
                    onEdit = { rootVm.push(Overlay.RuleEdit(rule.id)) },
                    onUp = { vm.moveRule(rule, up = true) },
                    onDown = { vm.moveRule(rule, up = false) },
                    onToggle = { vm.setRuleEnabled(rule, it) },
                )
            }
        }
        item(key = "digits") {
            GlassCard {
                StepperRow(
                    title = "连续数字串",
                    subtitle = "连续多少位数字才算「数字串」。手机号、邮箱、网址先识别，剩下的数字才按这个位数判断",
                    value = preset.digitMinLength,
                    min = PresetSettings.MIN_DIGIT_MIN_LENGTH,
                    max = PresetSettings.MAX_DIGIT_MIN_LENGTH,
                    onChange = vm::setDigitMinLength,
                )
            }
        }
    }
}

@Composable
private fun CustomRuleRow(
    rule: CustomRule,
    isFirst: Boolean,
    isLast: Boolean,
    onEdit: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val c = LocalAcrylicColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.rowFill)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onEdit)
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp)
            .testTag("rule_row_${rule.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                rule.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (rule.enabled) c.ink else c.inkTertiary,
            )
            Spacer(Modifier.height(2.dp))
            Text(ruleSummary(rule), style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
        }
        Spacer(Modifier.width(6.dp))
        GlassIconButton(Icons.Outlined.KeyboardArrowUp, "上移", onUp, size = 32.dp, enabled = !isFirst, modifier = Modifier.testTag("rule_up_${rule.id}"))
        Spacer(Modifier.width(4.dp))
        GlassIconButton(Icons.Outlined.KeyboardArrowDown, "下移", onDown, size = 32.dp, enabled = !isLast, modifier = Modifier.testTag("rule_down_${rule.id}"))
        Spacer(Modifier.width(4.dp))
        Switch(checked = rule.enabled, onCheckedChange = onToggle, modifier = Modifier.testTag("rule_switch_${rule.id}"))
    }
}

private fun ruleSummary(rule: CustomRule): String = buildString {
    append(rule.type.label)
    append(" · ").append(if (rule.regex) "正则" else "字面")
    append(" · ").append(rule.scope.label)
    append(" · ").append(rule.timing.label)
    if (rule.entityTypes.isNotEmpty()) append(" · 只作用于识别结果")
    append(" · ").append(rule.match.replace('\n', ' ').take(24))
}

/** 标题在左、加减号在右的数值行 */
@Composable
fun StepperRow(
    title: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val c = LocalAcrylicColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
        }
        Spacer(Modifier.width(12.dp))
        GlassIconButton(Icons.Outlined.Remove, "减少", onClick = { onChange(value - 1) }, size = 36.dp, enabled = value > min)
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = c.ink,
            modifier = Modifier.width(40.dp),
            textAlign = TextAlign.Center,
        )
        GlassIconButton(Icons.Outlined.Add, "增加", onClick = { onChange(value + 1) }, size = 36.dp, enabled = value < max)
    }
}
