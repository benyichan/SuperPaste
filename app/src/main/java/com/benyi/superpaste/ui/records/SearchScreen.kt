package com.benyi.superpaste.ui.records

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.domain.model.ResultLine
import com.benyi.superpaste.domain.search.SearchMatcher
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.EmptyHint
import com.benyi.superpaste.ui.components.FilterChip
import com.benyi.superpaste.ui.components.FormTextField
import com.benyi.superpaste.ui.components.GlassIconButton
import com.benyi.superpaste.ui.components.Highlight
import com.benyi.superpaste.ui.components.formatTime
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.CleanViewModel
import com.benyi.superpaste.vm.SearchItem
import com.benyi.superpaste.vm.SearchScope
import com.benyi.superpaste.vm.SearchViewModel

/**
 * 搜索页。范围二选一：「已记录数据」查库，「当前格式化结果」在内存里筛当前结果的每一行。
 *
 * @param resultLines 清洗页当前结果的各行，供「当前格式化结果」范围使用
 */
@Composable
fun SearchScreen(
    resultLines: List<ResultLine>,
    onClose: () -> Unit,
    onOpenRecord: (String) -> Unit,
) {
    val vm: SearchViewModel = viewModel()
    val cleanVm: CleanViewModel = viewModel()
    val state by vm.state.collectAsState()
    val history by vm.history.collectAsState()
    val tags by vm.tags.collectAsState()
    val context = LocalContext.current
    val c = LocalAcrylicColors.current
    val listState = rememberLazyListState()
    val tagNames = remember(tags) { tags.associate { it.id to it.name } }

    val inRecords = state.scope == SearchScope.RECORDS

    // 「当前格式化结果」范围：每项搜索词都要命中，类型筛选看这一行里有没有那种实体
    val resultItems = remember(state.scope, state.query, state.type, state.oldestFirst, resultLines) {
        if (state.scope != SearchScope.RESULT) {
            emptyList()
        } else {
            val matched = resultLines.withIndex().filter { (_, line) ->
                matchesRecordType(line, state.type) && SearchMatcher.matches(line.text, SearchMatcher.compact(line.text), state.query)
            }
            if (state.oldestFirst) matched.reversed() else matched
        }
    }

    val lastVisible by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 } }
    val recordCount = state.items.size
    LaunchedEffect(lastVisible, recordCount) {
        if (inRecords && recordCount > 0 && lastVisible >= recordCount - 3) vm.loadMore()
    }

    Column(Modifier.fillMaxSize().testTag("search_screen")) {
        AcrylicTopBar(title = "搜索", onBack = onClose)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FormTextField(
                value = state.query,
                onValueChange = vm::onQueryChange,
                label = "搜索词",
                modifier = Modifier.fillMaxWidth().testTag("search_field"),
                placeholder = "手机号、邮箱的一段也行，比如 1381234",
                onSearch = { vm.submit() },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(
                    text = SearchScope.RECORDS.label,
                    selected = inRecords,
                    onClick = { vm.setScope(SearchScope.RECORDS) },
                    modifier = Modifier.weight(1f).testTag("search_scope_records"),
                )
                FilterChip(
                    text = SearchScope.RESULT.label,
                    selected = !inRecords,
                    onClick = { vm.setScope(SearchScope.RESULT) },
                    modifier = Modifier.weight(1f).testTag("search_scope_result"),
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip("全部类型", selected = state.type == null, onClick = { vm.setType(null) })
                RecordType.entries.forEach { type ->
                    FilterChip(type.label, selected = state.type == type, onClick = { vm.setType(type) })
                }
                FilterChip(
                    text = if (state.oldestFirst) "旧→新" else "新→旧",
                    selected = state.oldestFirst,
                    onClick = vm::toggleSort,
                )
                if (inRecords) {
                    FilterChip("全部标签", selected = state.tagId == null, onClick = { vm.setTag(null) })
                    tags.forEach { tag ->
                        FilterChip(
                            text = tag.name,
                            selected = state.tagId == tag.id,
                            onClick = { vm.setTag(if (state.tagId == tag.id) null else tag.id) },
                        )
                    }
                }
            }

            if (state.query.isBlank() && inRecords && history.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = c.inkTertiary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("搜索历史", style = MaterialTheme.typography.labelMedium, color = c.inkTertiary, modifier = Modifier.weight(1f))
                    Text(
                        "清空",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accentDeep,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.clearHistory() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("search_clear_history"),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    history.forEach { item ->
                        HistoryChip(item.query, onClick = { vm.useHistory(item.query) }, onRemove = { vm.removeHistory(item.query) })
                    }
                }
            }

            val summary = when {
                !inRecords -> if (resultLines.isEmpty()) {
                    "清洗页还没有结果"
                } else if (state.query.isBlank()) {
                    "当前结果共 ${resultLines.size} 行"
                } else {
                    "当前结果里找到 ${resultItems.size} 行"
                }

                state.loading -> "搜索中…"
                state.query.isBlank() -> "输入搜索词开始找，或从下面的历史里选一条"
                else -> {
                    val n = state.total
                    when {
                        n == null && state.items.isEmpty() -> "没有找到匹配的记录"
                        n == null -> "找到多条匹配，下滑继续加载"
                        n == 0 -> "没有找到匹配的记录"
                        else -> "找到 $n 条记录"
                    }
                }
            }
            Text(summary, style = MaterialTheme.typography.bodySmall, color = c.inkSecondary, modifier = Modifier.testTag("search_summary"))
        }
        Spacer(Modifier.size(6.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("search_results"),
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (inRecords) {
                items(state.items, key = { (it as SearchItem.Saved).row.record.id }) { item ->
                    val row = (item as SearchItem.Saved).row
                    RecordRowView(
                        row = row,
                        tagNames = tagNames,
                        timeLabel = formatTime(row.record.createdAt),
                        selecting = false,
                        selected = false,
                        content = Highlight.search(row.record.content, state.submitted, c.accentSoft),
                        onClick = { onOpenRecord(row.record.id) },
                        onLongPress = {},
                        trailing = {
                            GlassIconButton(Icons.Outlined.ContentCopy, "复制这条记录", onClick = {
                                cleanVm.copyText(context, row.record.content, "已复制")
                            }, size = 34.dp)
                        },
                    )
                }
                if (state.loading) {
                    item(key = "loading") { FooterText("搜索中…", c.inkTertiary) }
                } else if (state.endReached && state.items.size >= RecordRepository.PAGE_SIZE) {
                    item(key = "end") { FooterText("已经到底了，共 ${state.items.size} 条", c.inkTertiary) }
                }
            } else {
                items(resultItems, key = { it.index }) { (index, line) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.rowFill),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            Highlight.search(line.text, state.query, c.accentSoft),
                            style = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                            modifier = Modifier.weight(1f).padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
                        )
                        GlassIconButton(Icons.Outlined.ContentCopy, "复制这一行", onClick = { cleanVm.copyLine(context, index) }, size = 34.dp)
                        Spacer(Modifier.size(6.dp))
                        GlassIconButton(Icons.Outlined.BookmarkAdd, "记录这一行", onClick = { cleanVm.recordLine(index) }, size = 34.dp)
                        Spacer(Modifier.size(6.dp))
                    }
                }
                if (resultItems.isEmpty()) {
                    item(key = "empty") {
                        EmptyHint(
                            if (resultLines.isEmpty()) "先在清洗页格式化一段文本" else "当前结果里没有匹配的行",
                            icon = Icons.Outlined.Search,
                        )
                    }
                }
            }
        }
    }
}

/** 记录库的四种类型，对应到当前结果的一行上：手机号 / 邮箱看实体，混合文本看有没有实体，普通文本看没有实体 */
private fun matchesRecordType(line: ResultLine, type: RecordType?): Boolean = when (type) {
    null -> true
    RecordType.PHONE -> line.entities.any { it.type == EntityType.PHONE }
    RecordType.EMAIL -> line.entities.any { it.type == EntityType.EMAIL }
    RecordType.MIXED -> line.entities.isNotEmpty()
    RecordType.TEXT -> line.entities.isEmpty()
}

@Composable
private fun FooterText(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = color, modifier = Modifier.padding(16.dp))
}

/** 一条搜索历史：点词再搜一次，点右侧的叉删掉这一条 */
@Composable
private fun HistoryChip(query: String, onClick: () -> Unit, onRemove: () -> Unit) {
    val c = LocalAcrylicColors.current
    Row(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(c.insetFill)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
            .testTag("search_history_$query"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(query, style = MaterialTheme.typography.labelMedium, color = c.ink, maxLines = 1, modifier = Modifier.widthIn(max = 200.dp))
        Icon(
            Icons.Outlined.Close,
            contentDescription = "删除这条历史",
            tint = c.inkTertiary,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onRemove)
                .padding(6.dp),
        )
    }
}
