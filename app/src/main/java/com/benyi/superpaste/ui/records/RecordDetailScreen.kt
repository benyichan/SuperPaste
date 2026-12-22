package com.benyi.superpaste.ui.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.data.db.Mappers
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.platform.ClipboardGateway
import com.benyi.superpaste.platform.ShareGateway
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.ConfirmDialog
import com.benyi.superpaste.ui.components.FilterChip
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.SectionTitle
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.components.formatTime
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.RecordsViewModel
import kotlinx.coroutines.flow.collectLatest

/** 来源原文超过这个长度就先折叠 */
private const val SOURCE_PREVIEW_CHARS = 200

/** 记录详情：内容、类型、标签、来源原文、命中规则、时间，可复制、分享、删除或恢复 */
@Composable
fun RecordDetailScreen(
    recordId: String,
    onClose: () -> Unit,
    onPickTags: () -> Unit,
) {
    val vm: RecordsViewModel = viewModel()
    val context = LocalContext.current
    val c = LocalAcrylicColors.current
    val tags by vm.tags.collectAsState()
    val tagNames = remember(tags) { tags.associate { it.id to it.name } }

    // first = 是否已经从库里读到了结果，second = 记录（被彻底删除后为 null）
    val loaded by produceState(false to null as RecordRepository.Row?, recordId) {
        AppGraph.records.observeRecord(recordId).collectLatest { value = true to it }
    }
    val row = loaded.second

    var source by remember { mutableStateOf<String?>(null) }
    var sourceExpanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }

    LaunchedEffect(loaded.first, row) {
        if (loaded.first && row == null) {
            Toasts.info("这条记录已经不存在了")
            onClose()
        }
    }

    LaunchedEffect(row?.record?.sourceId) {
        val sourceId = row?.record?.sourceId
        source = if (sourceId == null) {
            null
        } else {
            try {
                AppGraph.records.sourceById(sourceId)?.content
            } catch (e: Exception) {
                null
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除这条记录",
            message = "删除后进入回收站，可以再恢复。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                confirmDelete = false
                vm.moveToTrash(listOf(recordId)) { onClose() }
            },
            onDismiss = { confirmDelete = false },
        )
    }
    if (confirmWipe) {
        ConfirmDialog(
            title = "彻底删除这条记录",
            message = "删除后无法恢复。",
            confirmText = "彻底删除",
            danger = true,
            twoStep = true,
            onConfirm = {
                confirmWipe = false
                vm.deletePermanently(listOf(recordId))
                onClose()
            },
            onDismiss = { confirmWipe = false },
        )
    }

    val record = row?.record
    Column(Modifier.fillMaxSize().testTag("record_detail_screen")) {
        AcrylicTopBar(title = "记录详情", onBack = onClose)
        if (record == null) {
            Text(
                if (loaded.first) "" else "读取中…",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkTertiary,
                modifier = Modifier.padding(24.dp),
            )
            return@Column
        }
        val inTrash = record.deletedAt != null
        val type = RecordType.fromCode(record.type) ?: RecordType.TEXT
        val hitRules = Mappers.stringsOf(record.hitRules)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlassCard {
                SelectionContainer {
                    Text(
                        record.content,
                        style = MaterialTheme.typography.bodyLarge.copy(color = c.ink, lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.25f),
                        modifier = Modifier.testTag("record_detail_content"),
                    )
                }
            }
            GlassCard {
                SectionTitle("类型")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecordType.entries.forEach { t ->
                        FilterChip(
                            text = t.label,
                            selected = type == t,
                            onClick = { vm.changeType(record.id, t) },
                            modifier = Modifier.weight(1f).testTag("record_type_${t.code}"),
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                SectionTitle("标签", trailing = {
                    GlassButton("调整", onClick = onPickTags, height = 40.dp, modifier = Modifier.testTag("record_pick_tags"))
                })
                Spacer(Modifier.height(10.dp))
                if (row.tagIds.isEmpty()) {
                    Text("还没有标签", style = MaterialTheme.typography.bodyMedium, color = c.inkTertiary)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.tagIds.forEach { tagId ->
                            FilterChip(text = tagNames[tagId] ?: "已删除的标签", selected = true, onClick = onPickTags)
                        }
                    }
                }
            }
            GlassCard {
                SectionTitle("来源原文")
                Spacer(Modifier.height(8.dp))
                val text = source
                when {
                    text == null -> Text("这条记录没有留存来源原文", style = MaterialTheme.typography.bodyMedium, color = c.inkTertiary)
                    !sourceExpanded && text.length > SOURCE_PREVIEW_CHARS -> {
                        SelectionContainer {
                            Text(text.take(SOURCE_PREVIEW_CHARS) + "…", style = MaterialTheme.typography.bodyMedium, color = c.inkSecondary)
                        }
                        GlassButton(
                            "展开全文（共 ${text.length} 字）",
                            onClick = { sourceExpanded = true },
                            height = 40.dp,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }

                    else -> SelectionContainer {
                        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.inkSecondary)
                    }
                }
            }
            GlassCard {
                SectionTitle("命中规则")
                Spacer(Modifier.height(8.dp))
                Text(
                    if (hitRules.isEmpty()) "没有命中任何规则" else hitRules.joinToString("、"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (hitRules.isEmpty()) c.inkTertiary else c.ink,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "记录时间：${formatTime(record.createdAt)}" + if (inTrash) "\n删除时间：${formatTime(record.deletedAt ?: 0L)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Text("记录编号：${record.id}", style = MaterialTheme.typography.bodySmall, color = c.inkTertiary)
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (inTrash) {
                GlassButton("恢复", onClick = {
                    vm.restore(listOf(recordId))
                    onClose()
                }, modifier = Modifier.weight(1f).testTag("record_restore"))
                GlassButton("彻底删除", onClick = { confirmWipe = true }, tint = c.danger, modifier = Modifier.weight(1f))
            } else {
                GlassButton("复制", onClick = {
                    if (ClipboardGateway(context).copy(record.content)) Toasts.success("已复制") else Toasts.error("复制失败：剪切板不可用")
                }, modifier = Modifier.weight(1f).testTag("record_copy"))
                GlassButton("分享", onClick = { ShareGateway.share(context, record.content) }, modifier = Modifier.weight(1f))
                GlassButton("删除", onClick = { confirmDelete = true }, tint = c.danger, modifier = Modifier.weight(1f).testTag("record_delete"))
            }
        }
    }
}
