package com.benyi.superpaste.ui.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RestoreFromTrash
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.platform.ClipboardGateway
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.ConfirmDialog
import com.benyi.superpaste.ui.components.EmptyHint
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.GlassIconButton
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.components.ToolButton
import com.benyi.superpaste.ui.components.formatTime
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.RecordsViewModel

/** 回收站：删除的记录先到这里，可恢复、彻底删除、清空 */
@Composable
fun RecycleScreen(onClose: () -> Unit, onOpenRecord: (String) -> Unit) {
    val vm: RecordsViewModel = viewModel()
    val trash by vm.trash.collectAsState()
    val count by vm.trashCount.collectAsState()
    val tags by vm.tags.collectAsState()
    val context = LocalContext.current
    val c = LocalAcrylicColors.current
    val listState = rememberLazyListState()
    val tagNames = remember(tags) { tags.associate { it.id to it.name } }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.reloadTrash(silent = true) }
    val lastVisible by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 } }
    LaunchedEffect(lastVisible, trash.items.size) {
        if (trash.items.isNotEmpty() && lastVisible >= trash.items.size - 3) vm.loadMoreTrash()
    }

    if (confirmEmpty) {
        ConfirmDialog(
            title = "清空回收站",
            message = "把回收站里的 $count 条记录永久删除，删除后无法恢复。",
            confirmText = "清空回收站",
            danger = true,
            twoStep = true,
            onConfirm = {
                confirmEmpty = false
                vm.emptyTrash()
            },
            onDismiss = { confirmEmpty = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "彻底删除选中的记录",
            message = "把选中的 ${trash.selection.size} 条记录永久删除，删除后无法恢复。",
            confirmText = "彻底删除",
            danger = true,
            twoStep = true,
            onConfirm = {
                confirmDelete = false
                vm.deletePermanently(trash.selection.toList())
            },
            onDismiss = { confirmDelete = false },
        )
    }

    Column(Modifier.fillMaxSize().testTag("recycle_screen")) {
        AcrylicTopBar(title = "回收站", onBack = onClose, actions = {
            GlassIconButton(Icons.Outlined.DeleteSweep, "清空回收站", onClick = { confirmEmpty = true }, enabled = count > 0, modifier = Modifier.testTag("recycle_empty"))
        })
        Text(
            if (count == 0) "回收站是空的" else "共 $count 条。长按可以多选；这里的记录不在列表和搜索里",
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("recycle_list"),
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (trash.loaded && trash.items.isEmpty() && !trash.loading) {
                item(key = "empty") { EmptyHint("回收站里没有记录", icon = Icons.Outlined.DeleteSweep) }
            }
            items(trash.items, key = { it.record.id }) { row ->
                RecordRowView(
                    row = row,
                    tagNames = tagNames,
                    timeLabel = "删除于 ${formatTime(row.record.deletedAt ?: 0L)}",
                    selecting = trash.selecting,
                    selected = row.record.id in trash.selection,
                    onClick = {
                        if (trash.selecting) vm.toggleTrashSelected(row.record.id) else onOpenRecord(row.record.id)
                    },
                    onLongPress = { vm.longPressTrash(row.record.id) },
                    trailing = {
                        if (!trash.selecting) {
                            GlassIconButton(Icons.Outlined.ContentCopy, "复制这条记录", onClick = {
                                if (ClipboardGateway(context).copy(row.record.content)) Toasts.success("已复制") else Toasts.error("复制失败：剪切板不可用")
                            }, size = 34.dp)
                        }
                    },
                )
            }
            if (trash.loading) {
                item(key = "loading") {
                    Text("读取中…", style = MaterialTheme.typography.labelMedium, color = c.inkTertiary, modifier = Modifier.padding(16.dp))
                }
            }
        }
        if (trash.selecting) {
            GlassCard(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolButton(Icons.Outlined.RestoreFromTrash, "恢复 ${trash.selection.size}", onClick = {
                        if (trash.selection.isEmpty()) Toasts.info("还没有选中任何记录") else vm.restore(trash.selection.toList())
                    }, modifier = Modifier.weight(1f))
                    ToolButton(Icons.Outlined.DeleteForever, "彻底删除 ${trash.selection.size}", onClick = {
                        if (trash.selection.isEmpty()) Toasts.info("还没有选中任何记录") else confirmDelete = true
                    }, modifier = Modifier.weight(1f))
                    ToolButton(Icons.Outlined.RadioButtonUnchecked, "全选", onClick = vm::selectAllTrash, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                GlassButton("退出多选", onClick = vm::exitTrashSelection, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
