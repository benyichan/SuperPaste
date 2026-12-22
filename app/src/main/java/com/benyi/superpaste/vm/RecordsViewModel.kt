package com.benyi.superpaste.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.data.db.dao.TagCount
import com.benyi.superpaste.data.db.entity.TagEntity
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.ui.components.Toasts
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecordFilters(
    val type: RecordType? = null,
    val tagId: String? = null,
    val oldestFirst: Boolean = false,
)

data class RecordsUiState(
    val items: List<RecordRepository.Row> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val endReached: Boolean = false,
    val filters: RecordFilters = RecordFilters(),
    val selecting: Boolean = false,
    val selection: Set<String> = emptySet(),
)

data class TrashUiState(
    val items: List<RecordRepository.Row> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val endReached: Boolean = false,
    val selecting: Boolean = false,
    val selection: Set<String> = emptySet(),
)

/** 记录页、回收站、详情、标签共用的一份状态 */
class RecordsViewModel : ViewModel() {

    private val _state = MutableStateFlow(RecordsUiState())
    val state: StateFlow<RecordsUiState> = _state.asStateFlow()

    private val _trash = MutableStateFlow(TrashUiState())
    val trash: StateFlow<TrashUiState> = _trash.asStateFlow()

    val totalCount: StateFlow<Int> = AppGraph.records.activeCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val trashCount: StateFlow<Int> = AppGraph.records.trashCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val tags: StateFlow<List<TagEntity>> = AppGraph.records.tags
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tagCounts: StateFlow<Map<String, Int>> = AppGraph.records.tagCounts
        .map { list: List<TagCount> -> list.associate { it.tagId to it.n } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private var pageJob: Job? = null
    private var trashJob: Job? = null

    init {
        // 加密开关切换后数据库实例会换掉，列表要重新读一遍
        viewModelScope.launch {
            AppGraph.databaseSession.drop(1).collectLatest {
                reload(silent = true)
                if (_trash.value.loaded) reloadTrash(silent = true)
            }
        }
        // 记录数一变（清洗页记了新的、别处删了）就重新读，列表始终是最新的
        viewModelScope.launch {
            AppGraph.records.activeCount.drop(1).collectLatest { if (_state.value.loaded) reload(silent = true) }
        }
        viewModelScope.launch {
            AppGraph.records.trashCount.drop(1).collectLatest { if (_trash.value.loaded) reloadTrash(silent = true) }
        }
    }

    // ---------- 记录列表 ----------

    fun setType(type: RecordType?) = filter { it.copy(type = type) }

    fun setTag(tagId: String?) = filter { it.copy(tagId = tagId) }

    fun toggleSort() = filter { it.copy(oldestFirst = !it.oldestFirst) }

    private fun filter(change: (RecordFilters) -> RecordFilters) {
        val next = change(_state.value.filters)
        if (next == _state.value.filters) return
        _state.update { it.copy(filters = next, selecting = false, selection = emptySet()) }
        reload(silent = true)
    }

    /** 从头读第一页 */
    fun reload(silent: Boolean = false) {
        pageJob?.cancel()
        if (!silent) _state.update { it.copy(items = emptyList(), endReached = false) }
        _state.update { it.copy(loading = true, loaded = true) }
        val filters = _state.value.filters
        pageJob = viewModelScope.launch {
            try {
                val rows = AppGraph.records.page(filters.type, filters.tagId, filters.oldestFirst, offset = 0)
                _state.update { it.copy(items = rows, loading = false, endReached = rows.size < RecordRepository.PAGE_SIZE) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false) }
                Toasts.error("读取记录失败：${reason(e)}")
            }
        }
    }

    /** 往后读一页，接到列表尾部 */
    fun loadMore() {
        val current = _state.value
        if (current.loading || current.endReached || !current.loaded) return
        val filters = current.filters
        val offset = current.items.size
        _state.update { it.copy(loading = true) }
        pageJob = viewModelScope.launch {
            try {
                val rows = AppGraph.records.page(filters.type, filters.tagId, filters.oldestFirst, offset)
                _state.update { state ->
                    val fresh = rows.filter { row -> state.items.none { it.record.id == row.record.id } }
                    state.copy(items = state.items + fresh, loading = false, endReached = rows.size < RecordRepository.PAGE_SIZE)
                }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false) }
                Toasts.error("读取记录失败：${reason(e)}")
            }
        }
    }

    fun toggleSelecting() = _state.update { it.copy(selecting = !it.selecting, selection = emptySet()) }

    fun toggleSelected(id: String) = _state.update {
        it.copy(selection = if (id in it.selection) it.selection - id else it.selection + id)
    }

    fun longPress(id: String) = _state.update { it.copy(selecting = true, selection = it.selection + id) }

    fun selectAll() = _state.update { it.copy(selection = it.items.map { row -> row.record.id }.toSet()) }

    fun exitSelection() = _state.update { it.copy(selecting = false, selection = emptySet()) }

    /** 删除（进回收站）。确认框由界面负责 */
    fun moveToTrash(ids: List<String>, onDone: (() -> Unit)? = null) = viewModelScope.launch {
        try {
            val n = AppGraph.records.moveToTrash(ids)
            exitSelection()
            Toasts.success(if (n == 1) "已删除 1 条，可在回收站恢复" else "已删除 $n 条，可在回收站恢复")
            onDone?.invoke()
        } catch (e: Exception) {
            Toasts.error("删除失败：${reason(e)}")
        }
    }

    /** 一键清空：所有在用记录进回收站 */
    fun moveEverythingToTrash(onDone: (() -> Unit)? = null) = viewModelScope.launch {
        try {
            val n = AppGraph.records.moveEverythingToTrash()
            exitSelection()
            Toasts.success(if (n == 0) "记录本来就是空的" else "已把 $n 条记录移入回收站")
            onDone?.invoke()
        } catch (e: Exception) {
            Toasts.error("清空失败：${reason(e)}")
        }
    }

    fun changeType(id: String, type: RecordType) = viewModelScope.launch {
        try {
            AppGraph.records.setType(id, type)
            Toasts.success("类型已改为${type.label}")
        } catch (e: Exception) {
            Toasts.error("类型没有保存成功：${reason(e)}")
        }
    }

    // ---------- 回收站 ----------

    fun reloadTrash(silent: Boolean = false) {
        trashJob?.cancel()
        if (!silent) _trash.update { it.copy(items = emptyList(), endReached = false) }
        _trash.update { it.copy(loading = true, loaded = true) }
        trashJob = viewModelScope.launch {
            try {
                val rows = AppGraph.records.trashPage(offset = 0)
                _trash.update { it.copy(items = rows, loading = false, endReached = rows.size < RecordRepository.PAGE_SIZE) }
            } catch (e: Exception) {
                _trash.update { it.copy(loading = false) }
                Toasts.error("读取回收站失败：${reason(e)}")
            }
        }
    }

    fun loadMoreTrash() {
        val current = _trash.value
        if (current.loading || current.endReached || !current.loaded) return
        val offset = current.items.size
        _trash.update { it.copy(loading = true) }
        trashJob = viewModelScope.launch {
            try {
                val rows = AppGraph.records.trashPage(offset)
                _trash.update { state ->
                    val fresh = rows.filter { row -> state.items.none { it.record.id == row.record.id } }
                    state.copy(items = state.items + fresh, loading = false, endReached = rows.size < RecordRepository.PAGE_SIZE)
                }
            } catch (e: Exception) {
                _trash.update { it.copy(loading = false) }
                Toasts.error("读取回收站失败：${reason(e)}")
            }
        }
    }

    fun toggleTrashSelecting() = _trash.update { it.copy(selecting = !it.selecting, selection = emptySet()) }

    fun toggleTrashSelected(id: String) = _trash.update {
        it.copy(selection = if (id in it.selection) it.selection - id else it.selection + id)
    }

    fun longPressTrash(id: String) = _trash.update { it.copy(selecting = true, selection = it.selection + id) }

    fun selectAllTrash() = _trash.update { it.copy(selection = it.items.map { row -> row.record.id }.toSet()) }

    fun exitTrashSelection() = _trash.update { it.copy(selecting = false, selection = emptySet()) }

    fun restore(ids: List<String>) = viewModelScope.launch {
        try {
            val n = AppGraph.records.restore(ids)
            exitTrashSelection()
            Toasts.success(if (n == 1) "已恢复 1 条记录" else "已恢复 $n 条记录")
            reloadTrash()
        } catch (e: Exception) {
            Toasts.error("恢复失败：${reason(e)}")
        }
    }

    /** 永久删除。二次确认由界面负责 */
    fun deletePermanently(ids: List<String>) = viewModelScope.launch {
        try {
            val n = AppGraph.records.deletePermanently(ids)
            exitTrashSelection()
            Toasts.success(if (n == 1) "已永久删除 1 条记录" else "已永久删除 $n 条记录")
            reloadTrash()
        } catch (e: Exception) {
            Toasts.error("删除失败：${reason(e)}")
        }
    }

    fun emptyTrash(onDone: (() -> Unit)? = null) = viewModelScope.launch {
        try {
            val n = AppGraph.records.emptyTrash()
            exitTrashSelection()
            Toasts.success(if (n == 0) "回收站本来就是空的" else "回收站已清空，永久删除 $n 条")
            reloadTrash()
            onDone?.invoke()
        } catch (e: Exception) {
            Toasts.error("清空回收站失败：${reason(e)}")
        }
    }

    // ---------- 标签 ----------

    fun addTag(ids: List<String>, tagId: String, onDone: (() -> Unit)? = null) = viewModelScope.launch {
        try {
            AppGraph.records.addTag(ids, tagId)
            Toasts.success(if (ids.size == 1) "已打上标签" else "已给 ${ids.size} 条记录打上标签")
            exitSelection()
            onDone?.invoke()
        } catch (e: Exception) {
            Toasts.error("打标签失败：${reason(e)}")
        }
    }

    fun removeTag(ids: List<String>, tagId: String, onDone: (() -> Unit)? = null) = viewModelScope.launch {
        try {
            AppGraph.records.removeTag(ids, tagId)
            Toasts.success("已去掉标签")
            onDone?.invoke()
        } catch (e: Exception) {
            Toasts.error("去掉标签失败：${reason(e)}")
        }
    }

    /** 新建标签；返回它的 id。名字已存在时直接用原来那个。失败时提示并返回 null */
    fun createTag(name: String, onDone: (String?) -> Unit) = viewModelScope.launch {
        val trimmed = name.trim()
        try {
            val existed = AppGraph.records.tagByName(trimmed) != null
            val tag = AppGraph.records.ensureTag(trimmed)
            if (existed) {
                Toasts.info("标签「${tag.name}」已经存在，直接可用")
            } else {
                Toasts.success("已新建标签「${tag.name}」")
            }
            onDone(tag.id)
        } catch (e: Exception) {
            Toasts.error("新建标签失败：${reason(e)}")
            onDone(null)
        }
    }

    fun renameTag(id: String, name: String, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        try {
            val ok = AppGraph.records.renameTag(id, name)
            if (ok) {
                Toasts.success("标签已改名为「${name.trim()}」")
            } else {
                Toasts.error("已经有叫「${name.trim()}」的标签了")
            }
            onDone(ok)
        } catch (e: Exception) {
            Toasts.error("改名失败：${reason(e)}")
            onDone(false)
        }
    }

    fun deleteTag(id: String, name: String, onDone: (() -> Unit)? = null) = viewModelScope.launch {
        try {
            AppGraph.records.deleteTag(id)
            Toasts.success("已删除标签「$name」，记录本身不受影响")
            onDone?.invoke()
        } catch (e: Exception) {
            Toasts.error("删除标签失败：${reason(e)}")
        }
    }

    private fun reason(e: Throwable): String = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
}
