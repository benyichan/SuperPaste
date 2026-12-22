package com.benyi.superpaste.ui.clean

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.data.db.entity.CleanHistoryEntity
import com.benyi.superpaste.platform.ClipboardGateway
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.ConfirmDialog
import com.benyi.superpaste.ui.components.EmptyHint
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.GlassIconButton
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.components.formatSize
import com.benyi.superpaste.ui.components.formatTime
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.CleanHistoryViewModel
import com.benyi.superpaste.vm.CleanViewModel

/** 清洗历史：最多 20 条，可回填、删除、一键清空 */
@Composable
fun CleanHistoryScreen(onClose: () -> Unit) {
    val vm: CleanHistoryViewModel = viewModel()
    val cleanVm: CleanViewModel = viewModel()
    val history by vm.history.collectAsState(initial = emptyList())
    val c = LocalAcrylicColors.current
    var confirmClear by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<CleanHistoryEntity?>(null) }

    vm.onApply = { original, result -> cleanVm.applyHistory(original, result) }

    if (confirmClear) {
        ConfirmDialog(
            title = "清空清洗历史",
            message = "删除全部 ${history.size} 条清洗历史？记录库不受影响。",
            confirmText = "清空",
            danger = true,
            onConfirm = {
                confirmClear = false
                vm.clear()
            },
            onDismiss = { confirmClear = false },
        )
    }
    pendingDelete?.let { item ->
        ConfirmDialog(
            title = "删除这条历史",
            message = "只删除这条清洗历史，不影响已有记录。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                pendingDelete = null
                vm.delete(item.id)
            },
            onDismiss = { pendingDelete = null },
        )
    }

    Column(Modifier.fillMaxSize().testTag("clean_history_screen")) {
        AcrylicTopBar(
            title = "清洗历史",
            onBack = onClose,
            actions = {
                GlassIconButton(Icons.Outlined.DeleteSweep, "清空历史", onClick = { confirmClear = true }, enabled = history.isNotEmpty())
            },
        )
        Text(
            "最近 ${history.size} 条 · 最多保留 20 条；点条目回填到清洗页",
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("clean_history_list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (history.isEmpty()) {
                item(key = "empty") { EmptyHint("还没有清洗历史。点「格式化」后会自动存一条", icon = Icons.Outlined.History) }
            }
            items(history, key = { it.id }) { item ->
                HistoryRow(
                    item = item,
                    onClick = { vm.apply(item.original, item.result) },
                    onDelete = { pendingDelete = item },
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(item: CleanHistoryEntity, onClick: () -> Unit, onDelete: () -> Unit) {
    val c = LocalAcrylicColors.current
    val context = LocalContext.current
    GlassCard(contentPadding = PaddingValues(14.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                .testTag("history_row_${item.id}"),
        ) {
            Text(
                item.original.take(120).replace('\n', ' ') + if (item.original.length > 120) "…" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = c.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "结果 ${item.lineCount} 行 · 实体 ${item.entityTotal}" + if (item.failedCount > 0) " · 失败 ${item.failedCount}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = if (item.failedCount > 0) c.danger else c.inkSecondary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${formatTime(item.createdAt)} · 原文 ${formatSize(item.original.length)}",
                style = MaterialTheme.typography.labelSmall,
                color = c.inkTertiary,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassButton("回填", onClick = onClick, height = 40.dp, modifier = Modifier.weight(1f))
                GlassButton("复制原文", onClick = {
                    if (ClipboardGateway(context).copy(item.original)) Toasts.success("已复制原文") else Toasts.error("复制失败：剪切板不可用")
                }, height = 40.dp, modifier = Modifier.weight(1f))
                GlassButton("删除", onClick = onDelete, height = 40.dp, tint = c.danger, modifier = Modifier.weight(1f))
            }
        }
    }
}
