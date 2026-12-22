package com.benyi.superpaste.ui.records

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.data.db.entity.TagEntity
import com.benyi.superpaste.ui.components.AcrylicDialog
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.ConfirmDialog
import com.benyi.superpaste.ui.components.EmptyHint
import com.benyi.superpaste.ui.components.FormTextField
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.GlassIconButton
import com.benyi.superpaste.ui.components.SectionTitle
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.RecordsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val MAX_TAG_LENGTH = 12

/** 标签管理：新建、改名、删除 */
@Composable
fun TagsScreen(onClose: () -> Unit) {
    val vm: RecordsViewModel = viewModel()
    val tags by vm.tags.collectAsState()
    val tagCounts by vm.tagCounts.collectAsState()
    val c = LocalAcrylicColors.current
    var newName by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<TagEntity?>(null) }
    var deleting by remember { mutableStateOf<TagEntity?>(null) }

    Column(Modifier.fillMaxSize().testTag("tags_screen")) {
        AcrylicTopBar(title = "标签管理", onBack = onClose)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "create") {
                GlassCard {
                    SectionTitle("新建标签")
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FormTextField(
                            value = newName,
                            onValueChange = { if (it.length <= MAX_TAG_LENGTH) newName = it },
                            label = "标签名",
                            modifier = Modifier.weight(1f).testTag("tag_new_name"),
                        )
                        GlassButton("新建", onClick = {
                            if (newName.isBlank()) {
                                Toasts.info("先给标签起个名字")
                            } else {
                                vm.createTag(newName) { id -> if (id != null) newName = "" }
                            }
                        }, modifier = Modifier.testTag("tag_create"))
                    }
                }
            }
            if (tags.isEmpty()) {
                item(key = "empty") { EmptyHint("还没有标签。给记录打上标签，之后可以按标签筛选和搜索", icon = Icons.Outlined.Label) }
            }
            items(tags, key = { it.id }) { tag ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.rowFill)
                        .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp)
                        .testTag("tag_row_${tag.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Label, contentDescription = null, tint = c.accentDeep, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tag.name, style = MaterialTheme.typography.bodyLarge, color = c.ink, fontWeight = FontWeight.Medium)
                        val n = tagCounts[tag.id] ?: 0
                        Text("$n 条记录", style = MaterialTheme.typography.labelSmall, color = c.inkTertiary)
                    }
                    GlassIconButton(Icons.Outlined.Edit, "给标签 ${tag.name} 改名", onClick = { renaming = tag }, size = 36.dp)
                    Spacer(Modifier.size(4.dp))
                    GlassIconButton(Icons.Outlined.Delete, "删除标签 ${tag.name}", onClick = { deleting = tag }, size = 36.dp)
                }
            }
        }
    }

    renaming?.let { tag ->
        var text by remember(tag.id) { mutableStateOf(tag.name) }
        AcrylicDialog(
            onDismiss = { renaming = null },
            title = "标签改名",
            actions = {
                GlassButton("取消", onClick = { renaming = null }, modifier = Modifier.weight(1f))
                GlassButton("保存", onClick = {
                    if (text.isBlank()) {
                        Toasts.info("标签名不能为空")
                    } else {
                        vm.renameTag(tag.id, text) { ok -> if (ok) renaming = null }
                    }
                }, modifier = Modifier.weight(1f))
            },
        ) {
            FormTextField(
                value = text,
                onValueChange = { if (it.length <= MAX_TAG_LENGTH) text = it },
                label = "标签名",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    deleting?.let { tag ->
        ConfirmDialog(
            title = "删除标签「${tag.name}」",
            message = "只删除标签本身，带这个标签的记录不受影响。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                deleting = null
                vm.deleteTag(tag.id, tag.name)
            },
            onDismiss = { deleting = null },
        )
    }
}

/** 给一条或一批记录挑标签：点亮就是打上，点灭就是去掉 */
@Composable
fun TagPickerScreen(recordIds: List<String>, onClose: () -> Unit) {
    val vm: RecordsViewModel = viewModel()
    val tags by vm.tags.collectAsState()
    val c = LocalAcrylicColors.current
    var newName by rememberSaveable { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }

    val counts by produceState<Map<String, Int>>(emptyMap(), recordIds, tags, version) {
        value = try {
            withContext(Dispatchers.IO) { AppGraph.records.tagCountsFor(recordIds) }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    Column(Modifier.fillMaxSize().testTag("tag_picker_screen")) {
        AcrylicTopBar(title = if (recordIds.size == 1) "选择标签" else "给 ${recordIds.size} 条记录打标签", onBack = onClose)
        Text(
            "点亮是打上，点灭是去掉",
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "create") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormTextField(
                        value = newName,
                        onValueChange = { if (it.length <= MAX_TAG_LENGTH) newName = it },
                        label = "新标签名",
                        modifier = Modifier.weight(1f),
                    )
                    GlassButton("新建并打上", onClick = {
                        if (newName.isBlank()) {
                            Toasts.info("先给标签起个名字")
                        } else {
                            vm.createTag(newName) { id ->
                                if (id != null) {
                                    newName = ""
                                    vm.addTag(recordIds, id)
                                    version++
                                }
                            }
                        }
                    })
                }
            }
            if (tags.isEmpty()) {
                item(key = "empty") { EmptyHint("还没有标签，在上面新建一个", icon = Icons.Outlined.Label) }
            }
            items(tags, key = { it.id }) { tag ->
                val n = counts[tag.id] ?: 0
                val all = recordIds.isNotEmpty() && n == recordIds.size
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (all) c.selectionFill else c.rowFill)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (all) {
                                vm.removeTag(recordIds, tag.id) { version++ }
                            } else {
                                vm.addTag(recordIds, tag.id) { version++ }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("tag_pick_${tag.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (all) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (all) "已打上" else "未打上",
                        tint = if (all) c.accentDeep else c.inkTertiary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(14.dp))
                    Text(tag.name, style = MaterialTheme.typography.bodyLarge, color = c.ink, modifier = Modifier.weight(1f))
                    if (recordIds.size > 1 && n > 0 && !all) {
                        Text("$n / ${recordIds.size}", style = MaterialTheme.typography.labelSmall, color = c.inkTertiary)
                    }
                }
            }
        }
    }
}
