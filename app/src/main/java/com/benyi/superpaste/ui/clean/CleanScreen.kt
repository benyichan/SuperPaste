package com.benyi.superpaste.ui.clean

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.domain.model.Entity
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatResult
import com.benyi.superpaste.domain.model.ResultLine
import com.benyi.superpaste.domain.model.RuleStatus
import com.benyi.superpaste.domain.model.Stages
import com.benyi.superpaste.platform.ShareGateway
import com.benyi.superpaste.ui.components.AcrylicDialog
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.EmptyHint
import com.benyi.superpaste.ui.components.FilterChip
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.GlassIconButton
import com.benyi.superpaste.ui.components.Highlight
import com.benyi.superpaste.ui.components.InsetSurface
import com.benyi.superpaste.ui.components.ToolButton
import com.benyi.superpaste.ui.components.buttonFill
import com.benyi.superpaste.ui.components.formatSize
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.ui.theme.entityColors
import com.benyi.superpaste.vm.CleanViewModel
import com.benyi.superpaste.vm.DuplicatePrompt
import com.benyi.superpaste.vm.EntityPopup
import com.benyi.superpaste.vm.ENTITY_EXTRACTS
import com.benyi.superpaste.vm.ExtractSelection

/** 结果行数超过这个数就默认折叠 */
private const val RESULT_COLLAPSE_LIMIT = 8

/** 清洗页：输入卡在上，结果区在下，同一个列表里滚动 */
@Composable
fun CleanScreen(
    bottomPadding: PaddingValues,
    onOpenSearch: () -> Unit,
    onOpenTrial: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val vm: CleanViewModel = viewModel()
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val c = LocalAcrylicColors.current
    // 大文本 + 进度 tick 时重组频繁，整段结果文本只在行列表变化时重算
    val resultText = remember(state.resultLines) { state.resultLines.joinToString("\n") { it.text } }

    state.entityPopup?.let { popup -> EntityPopupDialog(vm, popup) }
    state.duplicatePrompt?.let { prompt ->
        DuplicateDialog(
            prompt = prompt,
            onSkip = { vm.resolveDuplicates(recordAnyway = false) },
            onRecordAnyway = { vm.resolveDuplicates(recordAnyway = true) },
            onDismiss = vm::dismissDuplicates,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding().testTag("clean_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "topbar") {
            AcrylicTopBar(title = "SuperPaste", actions = {
                GlassIconButton(Icons.Outlined.History, "清洗历史", onOpenHistory, modifier = Modifier.testTag("clean_history_entry"))
                GlassIconButton(Icons.Outlined.Search, "搜索记录", onOpenSearch)
            })
        }
        item(key = "input") {
            InputCard(
                vm = vm,
                input = state.input,
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                busy = state.busy,
                hasResult = state.result != null,
                onOpenTrial = onOpenTrial,
            )
        }
        val result = state.result
        if (result != null || state.busy) {
            item(key = "result_header") {
                ResultHeader(
                    vm = vm,
                    lineCount = state.resultLines.size,
                    durationMs = result?.durationMs ?: 0L,
                    entityCounts = result?.entityCounts.orEmpty(),
                    keepBlank = state.keepBlank ?: !(result?.settings?.preset?.dropBlankLines ?: true),
                    extract = state.extract,
                    selecting = state.selecting,
                    busy = state.busy,
                    progress = state.progress,
                    stale = state.stale,
                )
            }
            // 行数多时默认只显示前几条，其余折叠，支持展开
            val totalLines = state.resultLines.size
            val collapsed = totalLines > RESULT_COLLAPSE_LIMIT && !state.resultExpanded
            val shown = if (collapsed) RESULT_COLLAPSE_LIMIT else totalLines
            itemsIndexed(state.resultLines.take(shown), key = { index, _ -> "line_$index" }) { index, line ->
                ResultRow(
                    index = index,
                    line = line,
                    selecting = state.selecting,
                    selected = index in state.selection,
                    recorded = index in state.recorded,
                    onTapEntity = { vm.showEntity(index, it) },
                    onCopy = { vm.copyLine(context, index) },
                    onRecord = { vm.recordLine(index) },
                    onToggle = { vm.toggleSelected(index) },
                    onLongPress = { vm.longPress(index) },
                )
            }
            if (totalLines > RESULT_COLLAPSE_LIMIT && result != null) {
                item(key = "result_expand") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.buttonFill)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.toggleResultExpanded() }
                            .padding(vertical = 12.dp)
                            .testTag("clean_result_expand"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (state.resultExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = c.accentDeep,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (state.resultExpanded) "收起（共 $totalLines 行）" else "还有 ${totalLines - RESULT_COLLAPSE_LIMIT} 行，点此展开",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accentDeep,
                        )
                    }
                }
            }
            if (result != null) {
                item(key = "result_footer") {
                    ResultFooter(
                        vm = vm,
                        resultText = resultText,
                        selecting = state.selecting,
                        selectedCount = state.selection.size,
                        formatDepth = state.formatDepth,
                    )
                }
                item(key = "summary") {
                    SummaryBlock(result = result, expanded = state.summaryExpanded, onToggle = vm::toggleSummary)
                }
            }
        } else {
            item(key = "empty") {
                EmptyHint("粘贴文本后点「格式化」，清洗结果显示在这里", icon = Icons.Outlined.PlayArrow)
            }
        }
    }
}

@Composable
private fun InputCard(
    vm: CleanViewModel,
    input: String,
    canUndo: Boolean,
    canRedo: Boolean,
    busy: Boolean,
    hasResult: Boolean,
    onOpenTrial: () -> Unit,
) {
    val c = LocalAcrylicColors.current
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    GlassCard(Modifier.testTag("clean_input_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "输入",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = c.ink,
                modifier = Modifier.weight(1f),
            )
            if (input.isNotEmpty()) {
                val lines = input.count { it == '\n' } + 1
                Text(
                    "${formatSize(input.length)} · $lines 行",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkTertiary,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        InsetSurface(Modifier.testTag("clean_input")) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 132.dp, max = 240.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        focusRequester.requestFocus()
                    },
            ) {
                if (input.isEmpty()) {
                    Text(
                        "粘贴或输入要清洗的文本…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.inkTertiary,
                    )
                }
                BasicTextField(
                    value = input,
                    onValueChange = vm::onInputChange,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).testTag("clean_input_field"),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                    cursorBrush = SolidColor(c.accentDeep),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Default,
                    ),
                    maxLines = 10,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolButton(
                Icons.Outlined.ContentPaste, "剪切板",
                onClick = { vm.readClipboard(context) },
                modifier = Modifier.weight(1f).testTag("clean_read_clipboard"),
            )
            ToolButton(
                Icons.Outlined.Delete, "清空",
                onClick = vm::clearAll,
                enabled = input.isNotEmpty() || hasResult,
                modifier = Modifier.weight(1f).testTag("clean_clear"),
            )
            ToolButton(Icons.AutoMirrored.Outlined.Undo, "撤销", onClick = vm::undo, enabled = canUndo, modifier = Modifier.weight(1f).testTag("clean_undo"))
            ToolButton(Icons.AutoMirrored.Outlined.Redo, "恢复", onClick = vm::redo, enabled = canRedo, modifier = Modifier.weight(1f).testTag("clean_redo"))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton(
                "格式化",
                onClick = vm::format,
                icon = Icons.Outlined.PlayArrow,
                enabled = !busy,
                modifier = Modifier.weight(1f).testTag("clean_format"),
            )
            GlassButton("试运行", onClick = { vm.runTrial(onReady = onOpenTrial) }, enabled = !busy, modifier = Modifier.weight(1f).testTag("clean_trial"))
        }
        if (input.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            GlassButton("载入示例", onClick = vm::loadSample, modifier = Modifier.fillMaxWidth().testTag("clean_sample"))
        }
    }
}

@Composable
private fun ResultHeader(
    vm: CleanViewModel,
    lineCount: Int,
    durationMs: Long,
    entityCounts: Map<EntityType, Int>,
    keepBlank: Boolean,
    extract: ExtractSelection,
    selecting: Boolean,
    busy: Boolean,
    progress: Int?,
    stale: Boolean,
) {
    val c = LocalAcrylicColors.current
    val customRules by com.benyi.superpaste.data.AppGraph.rules.rules.collectAsState(initial = emptyList())
    val extractRules = customRules.filter { it.enabled && it.type == com.benyi.superpaste.domain.model.RuleType.EXTRACT }
    var extractMenu by remember { mutableStateOf(false) }
    val isFollow = extract.types == null && extract.ruleId == null
    GlassCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "结果",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = c.ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (busy) "处理中…" else "$lineCount 行 · ${durationMs}ms",
                style = MaterialTheme.typography.labelMedium,
                color = c.inkTertiary,
                modifier = Modifier.testTag("clean_result_meta"),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                text = if (keepBlank) "保留空行：开" else "保留空行：关",
                selected = keepBlank,
                onClick = { vm.setKeepBlank(!keepBlank) },
                modifier = Modifier.testTag("clean_keep_blank"),
            )
            Box {
                FilterChip(
                    text = if (isFollow) "提取" else "提取：${extract.label}",
                    selected = !isFollow,
                    onClick = { extractMenu = true },
                    modifier = Modifier.testTag("clean_extract"),
                )
                DropdownMenu(expanded = extractMenu, onDismissRequest = { extractMenu = false }) {
                    ENTITY_EXTRACTS.forEach { choice ->
                        DropdownMenuItem(
                            text = { Text(choice.label) },
                            onClick = {
                                extractMenu = false
                                vm.setExtract(choice)
                            },
                        )
                    }
                    if (extractRules.isNotEmpty()) {
                        DropdownMenuItem(text = { Text("—— 自定义提取规则 ——") }, enabled = false, onClick = {})
                        extractRules.forEach { rule ->
                            DropdownMenuItem(
                                text = { Text(rule.name) },
                                onClick = {
                                    extractMenu = false
                                    vm.setExtract(ExtractSelection(label = rule.name, ruleId = rule.id))
                                },
                            )
                        }
                    }
                }
            }
            FilterChip(
                text = if (selecting) "退出选择" else "选择",
                selected = selecting,
                onClick = vm::toggleSelecting,
                modifier = Modifier.testTag("clean_select"),
            )
        }
        if (busy) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(
                    progress = { (progress ?: 0) / 100f },
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
                Text(
                    progress?.let { "$it%" } ?: "处理中…",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkSecondary,
                )
            }
        }
        if (stale) {
            Spacer(Modifier.height(10.dp))
            Text(
                "输入已改动，结果还是上一次的。点「格式化」更新",
                style = MaterialTheme.typography.bodySmall,
                color = c.accentDeep,
            )
        }
        if (entityCounts.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                EntityType.entries.forEach { type ->
                    val n = entityCounts[type] ?: return@forEach
                    val (bg, fg) = c.entityColors(type)
                    Text(
                        "${type.label} $n",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("clean_count_${type.code}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultRow(
    index: Int,
    line: ResultLine,
    selecting: Boolean,
    selected: Boolean,
    recorded: Boolean,
    onTapEntity: (Entity) -> Unit,
    onCopy: () -> Unit,
    onRecord: () -> Unit,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
) {
    val c = LocalAcrylicColors.current
    val shape = RoundedCornerShape(16.dp)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val annotated = remember(line, c) { Highlight.entities(line.text, line.entities, c) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) c.selectionFill else c.rowFill)
            .then(if (selected) Modifier.border(1.dp, c.accentDeep.copy(alpha = 0.45f), shape) else Modifier)
            .pointerInput(line, selecting) {
                detectTapGestures(
                    onTap = { offset ->
                        if (selecting) {
                            onToggle()
                        } else {
                            val position = layout?.getOffsetForPosition(offset) ?: -1
                            line.entities.firstOrNull { position in it.start until it.end }?.let(onTapEntity)
                        }
                    },
                    onLongPress = { onLongPress() },
                )
            }
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "已选中" else "未选中",
                tint = if (selected) c.accentDeep else c.inkTertiary,
                modifier = Modifier.padding(end = 8.dp).size(20.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            if (line.text.isBlank()) {
                Text(
                    "空行",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkTertiary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                Text(
                    annotated,
                    style = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                    onTextLayout = { layout = it },
                    modifier = Modifier.testTag("clean_line_$index"),
                )
            }
            if (line.extracted && line.entities.isNotEmpty()) {
                val e = line.entities.first()
                Text("${e.type.label} · ${e.ruleName}", style = MaterialTheme.typography.labelSmall, color = c.inkTertiary)
            }
        }
        Spacer(Modifier.width(6.dp))
        GlassIconButton(
            icon = Icons.Outlined.ContentCopy,
            contentDescription = "复制这一行",
            onClick = onCopy,
            size = 34.dp,
            modifier = Modifier.testTag("clean_copy_$index"),
        )
        Spacer(Modifier.width(6.dp))
        if (recorded) {
            GlassIconButton(Icons.Filled.CheckCircle, "已记录", onClick = {}, size = 34.dp, iconTint = c.success, enabled = false)
        } else {
            GlassIconButton(
                icon = Icons.Outlined.BookmarkAdd,
                contentDescription = "记录这一行",
                onClick = onRecord,
                size = 34.dp,
                modifier = Modifier.testTag("clean_record_$index"),
            )
        }
    }
}

@Composable
private fun ResultFooter(
    vm: CleanViewModel,
    resultText: String,
    selecting: Boolean,
    selectedCount: Int,
    formatDepth: Int,
) {
    val context = LocalContext.current
    GlassCard(contentPadding = PaddingValues(14.dp)) {
        if (selecting) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolButton(Icons.Outlined.ContentCopy, "复制选中 $selectedCount", onClick = { vm.copySelected(context) }, modifier = Modifier.weight(1f))
                ToolButton(Icons.Outlined.BookmarkAdd, "记录选中 $selectedCount", onClick = vm::recordSelected, modifier = Modifier.weight(1f))
                ToolButton(Icons.Outlined.RadioButtonUnchecked, "全选", onClick = vm::selectAll, modifier = Modifier.weight(1f))
                ToolButton(Icons.Outlined.Delete, "退出选择", onClick = vm::toggleSelecting, modifier = Modifier.weight(1f))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolButton(Icons.Outlined.ContentCopy, "复制全部", onClick = { vm.copyAll(context) }, modifier = Modifier.weight(1f).testTag("clean_copy_all"))
                ToolButton(Icons.Outlined.BookmarkAdd, "记录全部", onClick = vm::recordAll, modifier = Modifier.weight(1f).testTag("clean_record_all"))
                ToolButton(Icons.Outlined.Share, "分享", onClick = { ShareGateway.share(context, resultText) }, modifier = Modifier.weight(1f).testTag("clean_share"))
                ToolButton(
                    Icons.AutoMirrored.Outlined.Undo, "撤销格式化",
                    onClick = vm::undoFormat,
                    enabled = formatDepth > 0,
                    modifier = Modifier.weight(1f).testTag("clean_undo_format"),
                )
            }
        }
    }
}

@Composable
private fun SummaryBlock(result: FormatResult, expanded: Boolean, onToggle: () -> Unit) {
    val c = LocalAcrylicColors.current
    var showAll by remember { mutableStateOf(false) }
    // 默认只显示有命中或失败的规则，其余（未命中/停用）收起
    val notable = result.summary.filter { it.status == RuleStatus.RAN || it.status == RuleStatus.FAILED }
    val shown = if (showAll || !expanded) result.summary else notable
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("clean_summary_toggle"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = c.inkSecondary)
            Spacer(Modifier.width(6.dp))
            Text(
                "执行摘要",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = c.ink,
                modifier = Modifier.weight(1f),
            )
            val failed = result.summary.count { it.status == RuleStatus.FAILED }
            Text(
                "${result.summary.count { it.status == RuleStatus.RAN }} 条命中 · $failed 条失败",
                style = MaterialTheme.typography.labelMedium,
                color = if (failed > 0) c.danger else c.inkTertiary,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            InsetSurface(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                Column {
                    var lastStage = -1
                    shown.forEach { item ->
                        if (item.stage != lastStage) {
                            lastStage = item.stage
                            Text(
                                Stages.NAMES.getOrElse(item.stage) { "" },
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkTertiary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                        }
                        SummaryRow(
                            name = item.name,
                            kind = item.kind.label,
                            status = statusText(item.status, item.hits),
                            message = item.message,
                        )
                    }
                    if (result.summary.size > notable.size) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (showAll) "收起未命中的规则" else "还有 ${result.summary.size - notable.size} 条未命中/停用，点此展开",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accentDeep,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showAll = !showAll }
                                .padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun statusText(status: RuleStatus, hits: Int): String = when (status) {
    RuleStatus.RAN -> "命中 $hits 次"
    RuleStatus.NO_MATCH -> "未命中"
    RuleStatus.DISABLED -> "已停用"
    RuleStatus.FAILED -> "执行失败，已跳过"
}

@Composable
private fun SummaryRow(name: String, kind: String, status: String, message: String) {
    val c = LocalAcrylicColors.current
    val failed = status.startsWith("执行失败")
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodySmall, color = if (failed) c.danger else c.ink, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(kind, style = MaterialTheme.typography.labelSmall, color = c.inkTertiary)
        Spacer(Modifier.width(10.dp))
        Text(status, style = MaterialTheme.typography.labelSmall, color = if (failed) c.danger else c.inkSecondary)
    }
    if (failed && message.isNotBlank()) {
        Text(message, style = MaterialTheme.typography.bodySmall, color = c.danger)
    }
}

/** 点中实体后的小卡：类型、命中规则、当前写法，带复制与记录 */
@Composable
private fun EntityPopupDialog(vm: CleanViewModel, popup: EntityPopup) {
    val context = LocalContext.current
    val c = LocalAcrylicColors.current
    val entity = popup.entity
    val current = vm.entityText(popup)
    val rawChanged = current != null && entity.raw != current
    AcrylicDialog(
        onDismiss = vm::dismissEntity,
        title = entity.type.label,
        actions = {
            if (rawChanged) {
                GlassButton("复制原始", onClick = { vm.copyEntity(context, popup, raw = true) }, modifier = Modifier.weight(1f))
            }
            GlassButton("复制", onClick = { vm.copyEntity(context, popup, raw = false) }, modifier = Modifier.weight(1f))
            GlassButton("记录", onClick = { vm.recordEntity(popup) }, modifier = Modifier.weight(1f))
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("命中规则：${entity.ruleName}", style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
            InsetSurface(Modifier.fillMaxWidth(), contentPadding = 10.dp) {
                Text(current ?: entity.raw, style = MaterialTheme.typography.bodyMedium, color = c.ink)
            }
            if (rawChanged) {
                Text("原始写法：", style = MaterialTheme.typography.labelSmall, color = c.inkTertiary)
                InsetSurface(Modifier.fillMaxWidth(), contentPadding = 10.dp) {
                    Text(entity.raw, style = MaterialTheme.typography.bodyMedium, color = c.inkSecondary)
                }
            }
        }
    }
}

/** 记录时撞上已有内容：让用户选跳过还是照样记 */
@Composable
private fun DuplicateDialog(
    prompt: DuplicatePrompt,
    onSkip: () -> Unit,
    onRecordAnyway: () -> Unit,
    onDismiss: () -> Unit,
) {
    AcrylicDialog(
        onDismiss = onDismiss,
        title = "内容已存在",
        text = "有 ${prompt.existing} 行内容已经在记录里。跳过就只记录不重复的行；仍然记录会再存一份。",
        actions = {
            GlassButton("跳过重复", onClick = onSkip, modifier = Modifier.weight(1f))
            GlassButton("仍然记录", onClick = onRecordAnyway, modifier = Modifier.weight(1f))
        },
    )
}
