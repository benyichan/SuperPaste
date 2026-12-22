package com.benyi.superpaste.ui.records

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.platform.ClipboardGateway
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.ConfirmDialog
import com.benyi.superpaste.ui.components.EmptyHint
import com.benyi.superpaste.ui.components.FilterChip
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.GlassIconButton
import com.benyi.superpaste.ui.components.InsetSurface
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.components.ToolButton
import com.benyi.superpaste.ui.components.formatTime
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.Overlay
import com.benyi.superpaste.vm.RecordsViewModel
import com.benyi.superpaste.vm.RootViewModel

/** 列表前面固定有几个 item（标题栏、搜索入口、筛选条），滚动到底部附近时用来算该不该读下一页 */
private const val HEADER_ITEMS = 3

/** 记录页：搜索入口、类型与标签筛选、分页列表、长按多选 */
@Composable
fun RecordsScreen(bottomPadding: PaddingValues, rootVm: RootViewModel) {
    val vm: RecordsViewModel = viewModel()
    val state by vm.state.collectAsState()
    val total by vm.totalCount.collectAsState()
    val trashCount by vm.trashCount.collectAsState()
    val tags by vm.tags.collectAsState()
    val tagCounts by vm.tagCounts.collectAsState()
    val context = LocalContext.current
    val c = LocalAcrylicColors.current
    val listState = rememberLazyListState()
    val tagNames = remember(tags) { tags.associate { it.id to it.name } }
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.reload(silent = true) }
    val lastVisible by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 } }
    LaunchedEffect(lastVisible, state.items.size) {
        if (state.items.isNotEmpty() && lastVisible >= HEADER_ITEMS + state.items.size - 3) vm.loadMore()
    }

    fun copyOne(row: RecordRepository.Row) {
        if (ClipboardGateway(context).copy(row.record.content)) Toasts.success("已复制") else Toasts.error("复制失败：剪切板不可用")
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "清空全部记录",
            message = "把 $total 条记录全部移入回收站。回收站里的内容可以恢复，也可以之后彻底删除。",
            confirmText = "移入回收站",
            danger = true,
            onConfirm = {
                confirmClear = false
                vm.moveEverythingToTrash()
            },
            onDismiss = { confirmClear = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "删除选中的记录",
            message = "把选中的 ${state.selection.size} 条记录移入回收站？之后可以在回收站恢复。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                confirmDelete = false
                vm.moveToTrash(state.selection.toList())
            },
            onDismiss = { confirmDelete = false },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("records_list"),
        state = listState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topbar") {
            Column {
                AcrylicTopBar(title = "记录", actions = {
                    GlassIconButton(Icons.Outlined.Label, "标签管理", onClick = { rootVm.push(Overlay.Tags) })
                    Box {
                        GlassIconButton(Icons.Outlined.MoreVert, "更多操作", onClick = { menu = true }, modifier = Modifier.testTag("records_more"))
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (trashCount > 0) "回收站（$trashCount）" else "回收站") },
                                leadingIcon = { Icon(Icons.Outlined.DeleteSweep, contentDescription = null) },
                                onClick = {
                                    menu = false
                                    rootVm.push(Overlay.RecycleBin)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("清空全部记录") },
                                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                onClick = {
                                    menu = false
                                    confirmClear = true
                                },
                            )
                        }
                    }
                })
                Text(
                    if (total == 0) "还没有记录。在清洗页点行尾的书签图标就能记下来" else "共 $total 条记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
        item(key = "search_entry") {
            InsetSurface(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { rootVm.push(Overlay.Search) }
                    .testTag("records_search_entry"),
                contentPadding = 12.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = c.inkTertiary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(10.dp))
                    Text("搜索已记录的内容", style = MaterialTheme.typography.bodyMedium, color = c.inkTertiary)
                }
            }
        }
        item(key = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip("全部类型", selected = state.filters.type == null, onClick = { vm.setType(null) })
                    RecordType.entries.forEach { type ->
                        FilterChip(
                            text = type.label,
                            selected = state.filters.type == type,
                            onClick = { vm.setType(type) },
                            modifier = Modifier.testTag("records_type_${type.code}"),
                        )
                    }
                    FilterChip(
                        text = if (state.filters.oldestFirst) "旧→新" else "新→旧",
                        selected = state.filters.oldestFirst,
                        onClick = vm::toggleSort,
                    )
                }
                if (tags.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip("全部标签", selected = state.filters.tagId == null, onClick = { vm.setTag(null) })
                        tags.forEach { tag ->
                            FilterChip(
                                text = "${tag.name} ${tagCounts[tag.id] ?: 0}",
                                selected = state.filters.tagId == tag.id,
                                onClick = { vm.setTag(if (state.filters.tagId == tag.id) null else tag.id) },
                            )
                        }
                    }
                }
            }
        }

        if (state.loaded && state.items.isEmpty() && !state.loading) {
            item(key = "empty") {
                EmptyHint(
                    if (total == 0) "还没有记录" else "这个筛选条件下没有记录",
                    icon = Icons.Outlined.BookmarkAdd,
                )
            }
        }

        items(state.items, key = { it.record.id }) { row ->
            RecordRowView(
                row = row,
                tagNames = tagNames,
                timeLabel = formatTime(row.record.createdAt),
                selecting = state.selecting,
                selected = row.record.id in state.selection,
                onClick = {
                    if (state.selecting) vm.toggleSelected(row.record.id) else rootVm.push(Overlay.RecordDetail(row.record.id))
                },
                onLongPress = { vm.longPress(row.record.id) },
                trailing = {
                    if (!state.selecting) {
                        GlassIconButton(Icons.Outlined.ContentCopy, "复制这条记录", onClick = { copyOne(row) }, size = 34.dp)
                    }
                },
            )
        }

        item(key = "footer") {
            when {
                state.selecting -> SelectionBar(
                    count = state.selection.size,
                    onCopy = {
                        val text = state.items.filter { it.record.id in state.selection }.joinToString("\n") { it.record.content }
                        if (state.selection.isEmpty()) {
                            Toasts.info("还没有选中任何记录")
                        } else if (ClipboardGateway(context).copy(text)) {
                            Toasts.success("已复制选中的 ${state.selection.size} 条")
                        } else {
                            Toasts.error("复制失败：剪切板不可用")
                        }
                    },
                    onDelete = {
                        if (state.selection.isEmpty()) Toasts.info("还没有选中任何记录") else confirmDelete = true
                    },
                    onTag = {
                        if (state.selection.isEmpty()) {
                            Toasts.info("还没有选中任何记录")
                        } else {
                            rootVm.push(Overlay.TagPicker(state.selection.toList()))
                        }
                    },
                    onSelectAll = vm::selectAll,
                    onExit = vm::exitSelection,
                )

                state.loading -> Text(
                    "读取中…",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkTertiary,
                    modifier = Modifier.padding(16.dp),
                )

                state.endReached && state.items.size >= RecordRepository.PAGE_SIZE -> Text(
                    "已经到底了，共 ${state.items.size} 条",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkTertiary,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

/** 多选状态下的操作条：四个等宽按钮，下面一个退出 */
@Composable
private fun SelectionBar(
    count: Int,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onTag: () -> Unit,
    onSelectAll: () -> Unit,
    onExit: () -> Unit,
) {
    GlassCard(contentPadding = PaddingValues(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolButton(Icons.Outlined.ContentCopy, "复制 $count", onClick = onCopy, modifier = Modifier.weight(1f))
            ToolButton(Icons.Outlined.Delete, "删除 $count", onClick = onDelete, modifier = Modifier.weight(1f))
            ToolButton(Icons.Outlined.BookmarkAdd, "加标签", onClick = onTag, modifier = Modifier.weight(1f))
            ToolButton(Icons.Outlined.RadioButtonUnchecked, "全选", onClick = onSelectAll, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        GlassButton("退出多选", onClick = onExit, icon = Icons.Outlined.SwapVert, modifier = Modifier.fillMaxWidth())
    }
}
