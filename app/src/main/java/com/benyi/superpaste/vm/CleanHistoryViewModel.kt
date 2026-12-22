package com.benyi.superpaste.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.ui.components.Toasts
import kotlinx.coroutines.launch

/** 清洗历史：查看、回填、删除、清空 */
class CleanHistoryViewModel : ViewModel() {

    val history = AppGraph.cleanHistory.history

    /** 回填到清洗页：把原文与结果还原到输入区/结果区，由 RootScreen 协调 */
    var onApply: ((original: String, result: String) -> Unit)? = null

    fun apply(original: String, result: String) {
        onApply?.invoke(original, result)
        Toasts.success("已把这条历史回填到清洗页")
    }

    fun delete(id: Long) = viewModelScope.launch {
        try {
            AppGraph.cleanHistory.delete(id)
            Toasts.success("已删除这条历史")
        } catch (e: Exception) {
            Toasts.error("删除失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun clear() = viewModelScope.launch {
        try {
            AppGraph.cleanHistory.clear()
            Toasts.success("清洗历史已清空")
        } catch (e: Exception) {
            Toasts.error("清空失败：${e.message ?: e.javaClass.simpleName}")
        }
    }
}
