package com.benyi.superpaste.vm

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import com.benyi.superpaste.platform.IntentInbox
import com.benyi.superpaste.ui.Tab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 盖在四个主页之上的全屏页面。压栈显示，返回键出栈 */
sealed interface Overlay {
    data object Search : Overlay
    data object RecycleBin : Overlay
    data object Tags : Overlay
    data object TrialDiff : Overlay
    data object CleanHistory : Overlay

    /** ruleId 为 null 表示新建 */
    data class RuleEdit(val ruleId: String?) : Overlay
    data class RecordDetail(val id: String) : Overlay

    /** 给一批记录挑标签 */
    data class TagPicker(val recordIds: List<String>) : Overlay
}

/**
 * 导航状态：当前 Tab + 覆盖页栈。放在 ViewModel 里，旋转屏幕不丢。
 */
class RootViewModel : ViewModel() {

    private val _tab = MutableStateFlow(Tab.CLEAN)
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    private val _overlays = mutableStateListOf<Overlay>()
    val overlays: SnapshotStateList<Overlay> = _overlays

    private val _incoming = MutableStateFlow<IntentInbox.Incoming?>(null)

    /** 别的应用分享或「处理文本」送进来的内容，清洗页消费后置空 */
    val incoming: StateFlow<IntentInbox.Incoming?> = _incoming.asStateFlow()

    fun switchTab(tab: Tab) {
        _overlays.clear()
        _tab.value = tab
    }

    fun push(overlay: Overlay) {
        if (_overlays.lastOrNull() == overlay) return
        _overlays.add(overlay)
    }

    fun pop() {
        if (_overlays.isNotEmpty()) _overlays.removeAt(_overlays.lastIndex)
    }

    fun popAll() = _overlays.clear()

    fun offerIncoming(incoming: IntentInbox.Incoming?) {
        if (incoming == null) return
        _overlays.clear()
        _tab.value = Tab.CLEAN
        _incoming.value = incoming
    }

    fun consumeIncoming() {
        _incoming.value = null
    }
}
