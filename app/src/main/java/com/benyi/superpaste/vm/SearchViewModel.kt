package com.benyi.superpaste.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.data.db.entity.SearchHistoryEntity
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.domain.model.ResultLine
import com.benyi.superpaste.domain.search.SearchMatcher
import com.benyi.superpaste.ui.components.Toasts
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SearchScope(val label: String) {
    RECORDS("已记录数据"),
    RESULT("当前格式化结果"),
}

/** 一条搜索结果：要么是库里的记录，要么是当前结果里的一行 */
sealed interface SearchItem {
    data class Saved(val row: RecordRepository.Row) : SearchItem
    data class Line(val index: Int, val line: ResultLine) : SearchItem
}

data class SearchUiState(
    val scope: SearchScope = SearchScope.RECORDS,
    val query: String = "",
    /** 实际拿去搜的词（输入停顿后才更新） */
    val submitted: String = "",
    val items: List<SearchItem> = emptyList(),
    /** SQL 计数的总数；搜索词超过 SQL 上限时计数会偏大，置 null 由界面给模糊表述 */
    val total: Int? = null,
    val loading: Boolean = false,
    val endReached: Boolean = false,
    /** SQL 分页游标：按数据库返回的行数推进，与 items（内存过滤后）的长度无关 */
    val sqlOffset: Int = 0,
    val type: RecordType? = null,
    val tagId: String? = null,
    val oldestFirst: Boolean = false,
)

/**
 * 搜索页。「已记录数据」走数据库；「当前格式化结果」由界面在内存里筛，这里只管搜索词和筛选条件。
 */
@OptIn(FlowPreview::class)
class SearchViewModel : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    /** 输入框里的词，防抖后再真正去搜 */
    private val typed = MutableStateFlow("")

    val history: StateFlow<List<SearchHistoryEntity>> = AppGraph.records.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tags = AppGraph.records.tags
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            typed.drop(1).debounce(DEBOUNCE_MS).collectLatest { search(it, remember = false) }
        }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        typed.value = query
    }

    /** 键盘上的搜索键，或点了一条历史 */
    fun submit() = viewModelScope.launch { search(_state.value.query, remember = true) }

    fun setScope(scope: SearchScope) {
        if (scope == _state.value.scope) return
        _state.update { it.copy(scope = scope, items = emptyList(), total = null) }
        if (scope == SearchScope.RECORDS) viewModelScope.launch { search(_state.value.query, remember = false) }
    }

    fun setType(type: RecordType?) = refilter { it.copy(type = type) }

    fun setTag(tagId: String?) = refilter { it.copy(tagId = tagId) }

    fun toggleSort() = refilter { it.copy(oldestFirst = !it.oldestFirst) }

    private fun refilter(change: (SearchUiState) -> SearchUiState) {
        _state.update(change)
        if (_state.value.scope == SearchScope.RECORDS) viewModelScope.launch { search(_state.value.query, remember = false) }
    }

    fun useHistory(query: String) {
        onQueryChange(query)
        submit()
    }

    fun removeHistory(query: String) = viewModelScope.launch {
        try {
            AppGraph.records.removeHistory(query)
            Toasts.success("已删除这条搜索历史")
        } catch (e: Exception) {
            Toasts.error("删除搜索历史失败：${reason(e)}")
        }
    }

    fun clearHistory() = viewModelScope.launch {
        try {
            AppGraph.records.clearHistory()
            Toasts.success("搜索历史已清空")
        } catch (e: Exception) {
            Toasts.error("清空搜索历史失败：${reason(e)}")
        }
    }

    fun loadMore() {
        val current = _state.value
        if (current.scope != SearchScope.RECORDS || current.loading || current.endReached || current.items.isEmpty()) return
        val sqlOffset = current.sqlOffset
        _state.update { it.copy(loading = true) }
        searchJob = viewModelScope.launch {
            try {
                val rows = AppGraph.records.search(current.submitted, current.type, current.tagId, current.oldestFirst, sqlOffset)
                _state.update {
                    val fresh = rows.filter { row -> it.items.none { item -> (item as? SearchItem.Saved)?.row?.record?.id == row.record.id } }
                    it.copy(
                        items = it.items + fresh.map { SearchItem.Saved(it) },
                        sqlOffset = sqlOffset + rows.size,
                        loading = false,
                        endReached = rows.size < RecordRepository.PAGE_SIZE,
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false) }
                Toasts.error("搜索失败：${reason(e)}")
            }
        }
    }

    private suspend fun search(query: String, remember: Boolean) {
        searchJob?.cancel()
        if (remember && query.isNotBlank()) {
            try {
                AppGraph.records.touchHistory(query)
            } catch (e: Exception) {
                // 历史记不上不影响搜索
            }
        }
        _state.update { it.copy(submitted = query, items = emptyList(), total = null, endReached = false, sqlOffset = 0) }
        if (_state.value.scope != SearchScope.RECORDS) return
        val s = _state.value
        _state.update { it.copy(loading = true) }
        try {
            // 词数超过 SQL 上限时 SQL 计数偏大，干脆不给具体数
            val overTermLimit = SearchMatcher.terms(query).size > RecordRepository.SQL_TERM_LIMIT
            val count = if (overTermLimit) null else AppGraph.records.searchCount(query, s.type, s.tagId)
            val rows = AppGraph.records.search(query, s.type, s.tagId, s.oldestFirst, offset = 0)
            _state.update {
                it.copy(
                    items = rows.map { row -> SearchItem.Saved(row) },
                    total = count,
                    sqlOffset = rows.size,
                    loading = false,
                    endReached = rows.size < RecordRepository.PAGE_SIZE,
                )
            }
        } catch (e: Exception) {
            _state.update { it.copy(loading = false) }
            Toasts.error("搜索失败：${reason(e)}")
        }
    }

    private fun reason(e: Throwable): String = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

    companion object {
        private const val DEBOUNCE_MS = 500L
    }
}
