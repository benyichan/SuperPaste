package com.benyi.superpaste.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.PresetSettings
import com.benyi.superpaste.domain.model.TabMode
import com.benyi.superpaste.domain.settings.AppSettings
import com.benyi.superpaste.domain.settings.editPreset
import com.benyi.superpaste.domain.settings.withEnabled
import com.benyi.superpaste.ui.components.Toasts
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RulesUiState(
    val settings: AppSettings = AppSettings(),
    val rules: List<CustomRule> = emptyList(),
    val loaded: Boolean = false,
)

/** 规则页：九条预设的开关与选项，自定义规则的启停、排序 */
class RulesViewModel : ViewModel() {

    val state: StateFlow<RulesUiState> = combine(AppGraph.settings.settings, AppGraph.rules.rules) { settings, rules ->
        RulesUiState(settings = settings, rules = rules, loaded = true)
    }
        .catch { e ->
            Toasts.error("读取规则失败：${reason(e)}")
            emit(RulesUiState(loaded = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RulesUiState())

    fun setPreset(id: String, enabled: Boolean) {
        val name = com.benyi.superpaste.domain.rules.Presets.nameOf(id) ?: "预设规则"
        edit(
            ok = if (enabled) "已开启「$name」" else "已关闭「$name」",
            fail = "「$name」的开关没有保存成功",
        ) { it.editPreset { p -> p.withEnabled(id, enabled) } }
    }

    fun setTabMode(mode: TabMode) = edit(ok = "制表符改为${mode.label}", fail = "制表符设置没有保存成功") {
        it.editPreset { p -> p.copy(tabMode = mode) }
    }

    /** 连续数字串的位数，范围 2–19 */
    fun setDigitMinLength(value: Int) {
        val clamped = value.coerceIn(PresetSettings.MIN_DIGIT_MIN_LENGTH, PresetSettings.MAX_DIGIT_MIN_LENGTH)
        edit(ok = "连续 $clamped 位及以上的数字算数字串", fail = "数字串位数没有保存成功") {
            it.editPreset { p -> if (p.digitMinLength == clamped) p else p.copy(digitMinLength = clamped) }
        }
    }

    fun setRuleEnabled(rule: CustomRule, enabled: Boolean) = viewModelScope.launch {
        try {
            AppGraph.rules.setEnabled(rule.id, enabled)
            Toasts.success(if (enabled) "已启用「${rule.name}」" else "已停用「${rule.name}」")
        } catch (e: Exception) {
            Toasts.error("规则开关没有保存成功：${reason(e)}")
        }
    }

    /** 上移或下移一位；已经在头上了就提示一下 */
    fun moveRule(rule: CustomRule, up: Boolean) = viewModelScope.launch {
        try {
            val moved = AppGraph.rules.move(rule.id, up)
            if (moved) {
                Toasts.success(if (up) "「${rule.name}」已上移" else "「${rule.name}」已下移")
            } else {
                Toasts.info(if (up) "「${rule.name}」已经在最上面了" else "「${rule.name}」已经在最下面了")
            }
        } catch (e: Exception) {
            Toasts.error("排序没有保存成功：${reason(e)}")
        }
    }

    fun deleteRule(rule: CustomRule, onDone: () -> Unit) = viewModelScope.launch {
        try {
            AppGraph.rules.delete(rule.id)
            Toasts.success("已删除规则「${rule.name}」")
            onDone()
        } catch (e: Exception) {
            Toasts.error("删除失败：${reason(e)}")
        }
    }

    /** 新增的排在最后，修改的保留原位置。失败抛异常，由编辑页展示原因 */
    suspend fun save(rule: CustomRule): CustomRule = AppGraph.rules.save(rule)

    private fun edit(ok: String, fail: String, transform: (AppSettings) -> AppSettings) = viewModelScope.launch {
        try {
            AppGraph.settings.update(transform)
            Toasts.success(ok)
        } catch (e: Exception) {
            Toasts.error("$fail：${reason(e)}")
        }
    }

    private fun reason(e: Throwable): String = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
}
