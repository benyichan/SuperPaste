package com.benyi.superpaste.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.domain.backup.BackupCodec
import com.benyi.superpaste.domain.backup.BackupCrypto
import com.benyi.superpaste.domain.backup.BackupData
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.settings.ThemeMode
import com.benyi.superpaste.domain.settings.editRecognize
import com.benyi.superpaste.ui.components.AcrylicDialog
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.ConfirmDialog
import com.benyi.superpaste.ui.components.FilterChip
import com.benyi.superpaste.ui.components.FormTextField
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.GlassIconButton
import com.benyi.superpaste.ui.components.SectionTitle
import com.benyi.superpaste.ui.components.SwitchRow
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** 备份文件读出来后等用户选「合并」还是「覆盖」 */
private class PendingImport(val data: BackupData)

/** 设置页：规则入口、识别与提取、记录、外观、数据与隐私、关于 */
@Composable
fun SettingsScreen(bottomPadding: PaddingValues, onOpenRules: () -> Unit) {
    val vm: SettingsViewModel = viewModel()
    val settings by vm.settings.collectAsState()
    val busy by vm.busy.collectAsState()
    val fileEncrypted by vm.fileEncrypted.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = LocalAcrylicColors.current
    val recognize = settings.format.recognize

    var exportPassword by remember { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var encryptedImport by remember { mutableStateOf<ByteArray?>(null) }
    var pendingImport by remember { mutableStateOf<PendingImport?>(null) }
    var pendingEncrypt by remember { mutableStateOf<Boolean?>(null) }
    var confirmClearRecords by remember { mutableStateOf(false) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var startupIssueShown by rememberSaveable { mutableStateOf(false) }

    fun stamp(): String = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").format(LocalDateTime.now())

    fun decodeImport(bytes: ByteArray) {
        val data = try {
            BackupCodec.decode(String(bytes, Charsets.UTF_8))
        } catch (e: Exception) {
            Toasts.error(e.message ?: "备份文件读不出来")
            return
        }
        pendingImport = PendingImport(data)
    }

    val exportPlain = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val target = uri ?: return@rememberLauncherForActivityResult
        scope.launch { writeExport(context, target, vm, password = null) }
    }
    val exportEncrypted = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val target = uri ?: return@rememberLauncherForActivityResult
        val password = exportPassword
        exportPassword = null
        if (password.isNullOrEmpty()) {
            Toasts.error("没有拿到密码，备份没有导出")
        } else {
            scope.launch { writeExport(context, target, vm, password = password) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val source = uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(source)?.use { it.readBytes() }
                }
            } catch (e: Exception) {
                null
            }
            if (bytes == null) {
                Toasts.error("读不到这个文件")
                return@launch
            }
            if (BackupCrypto.isEncrypted(bytes)) {
                encryptedImport = bytes
            } else {
                decodeImport(bytes)
            }
        }
    }

    // ---------- 对话框 ----------

    if (busy != null) {
        Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
            GlassCard(blur = false, elevation = 22.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = c.accentDeep)
                    Text(busy.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                }
            }
        }
    }

    if (showExportDialog) {
        var password by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        AcrylicDialog(
            onDismiss = { showExportDialog = false },
            title = "导出备份",
            text = "备份包含全部记录（含回收站）、来源原文、标签、自定义规则和设置。设一个密码，文件会整体加密；留空就是普通的 JSON 文本。",
            actions = {
                GlassButton("取消", onClick = { showExportDialog = false }, modifier = Modifier.weight(1f))
                GlassButton("选择保存位置", onClick = {
                    when {
                        password.isEmpty() -> {
                            showExportDialog = false
                            exportPlain.launch("SuperPaste-备份-${stamp()}.json")
                        }

                        password.length < 6 -> Toasts.error("密码至少 6 位")
                        password != confirm -> Toasts.error("两次输入的密码不一样")
                        else -> {
                            exportPassword = password
                            showExportDialog = false
                            exportEncrypted.launch("SuperPaste-备份-${stamp()}.spbk")
                        }
                    }
                }, modifier = Modifier.weight(1f).testTag("settings_export_confirm"))
            },
        ) {
            FormTextField(password, { password = it }, "密码（可选）", modifier = Modifier.fillMaxWidth(), password = true)
            FormTextField(confirm, { confirm = it }, "再输一次", modifier = Modifier.fillMaxWidth(), password = true)
        }
    }

    encryptedImport?.let { bytes ->
        var password by remember { mutableStateOf("") }
        AcrylicDialog(
            onDismiss = { encryptedImport = null },
            title = "这个备份有密码",
            text = "输入导出时设的密码。",
            actions = {
                GlassButton("取消", onClick = { encryptedImport = null }, modifier = Modifier.weight(1f))
                GlassButton("解开", onClick = {
                    val plain = try {
                        BackupCrypto.decrypt(bytes, password.toCharArray())
                    } catch (e: Exception) {
                        null
                    }
                    if (plain == null) {
                        Toasts.error("密码不对，或者文件已经损坏")
                    } else {
                        encryptedImport = null
                        decodeImport(plain)
                    }
                }, modifier = Modifier.weight(1f))
            },
        ) {
            FormTextField(password, { password = it }, "密码", modifier = Modifier.fillMaxWidth(), password = true)
        }
    }

    pendingImport?.let { pending ->
        AcrylicDialog(
            onDismiss = { pendingImport = null },
            title = "导入备份",
            text = "备份里有 ${pending.data.records.size} 条记录、${pending.data.tags.size} 个标签、${pending.data.rules.size} 条自定义规则。\n\n合并：已有的内容不会丢，重复的跳过。\n覆盖：先清空现在的数据再导入，导入前会在应用内留一份当前数据的副本。",
            actions = {
                GlassButton("取消", onClick = { pendingImport = null }, modifier = Modifier.weight(1f))
                GlassButton("合并", onClick = {
                    pendingImport = null
                    vm.importBackup(pending.data, overwrite = false) {}
                }, modifier = Modifier.weight(1f).testTag("settings_import_merge"))
                GlassButton("覆盖", onClick = {
                    pendingImport = null
                    scope.launch {
                        // 覆盖前先在应用内留底；留底失败就取消导入，不能违背承诺
                        val stash = vm.stashBeforeOverwrite()
                        if (stash == null) {
                            Toasts.error("留底失败，已取消覆盖导入；可改用「合并」或先排除磁盘问题")
                        } else {
                            vm.importBackup(pending.data, overwrite = true) {}
                        }
                    }
                }, tint = c.danger, modifier = Modifier.weight(1f).testTag("settings_import_overwrite"))
            },
        )
    }

    pendingEncrypt?.let { target ->
        ConfirmDialog(
            title = if (target) "开启本地加密" else "关闭本地加密",
            message = if (target) {
                "整个数据库会被重建并加密，记录里的内容在应用里仍然是明文显示。切换期间请不要离开这个页面。"
            } else {
                "数据库会被重建成不加密的文件。切换期间请不要离开这个页面。"
            },
            confirmText = if (target) "开启加密" else "关闭加密",
            danger = !target,
            onConfirm = {
                pendingEncrypt = null
                vm.migrateEncryption(target) {}
            },
            onDismiss = { pendingEncrypt = null },
        )
    }

    if (confirmClearRecords) {
        ConfirmDialog(
            title = "清空全部记录",
            message = "把全部记录移入回收站。之后可以在回收站恢复，或者清空回收站永久删除。",
            confirmText = "移入回收站",
            danger = true,
            onConfirm = {
                confirmClearRecords = false
                vm.clearAllRecords { }
            },
            onDismiss = { confirmClearRecords = false },
        )
    }
    if (confirmEmptyTrash) {
        ConfirmDialog(
            title = "清空回收站",
            message = "回收站里的记录会被永久删除，无法恢复。",
            confirmText = "清空回收站",
            danger = true,
            twoStep = true,
            onConfirm = {
                confirmEmptyTrash = false
                vm.emptyTrash { }
            },
            onDismiss = { confirmEmptyTrash = false },
        )
    }

    // ---------- 页面 ----------

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("settings_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "topbar") { AcrylicTopBar(title = "设置") }
        if (!startupIssueShown && vm.startupIssue != null) {
            item(key = "issue") {
                GlassCard(blur = false, highlight = false) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            vm.startupIssue.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accentDeep,
                            modifier = Modifier.weight(1f),
                        )
                        GlassIconButton(Icons.Outlined.DeleteSweep, "知道了", onClick = {
                            startupIssueShown = true
                            vm.clearStartupIssue()
                        }, size = 34.dp)
                    }
                }
            }
        }
        item(key = "clean") {
            GlassCard {
                SectionTitle("清洗与识别")
                ActionRow("规则与预设", "九条预设的开关、自定义规则、数字串位数", onClick = onOpenRules)
                SwitchRow(
                    title = "识别手机号、邮箱、网址等",
                    subtitle = "关掉后不高亮、不提取",
                    checked = recognize.enabled,
                    onCheckedChange = { on -> vm.update(if (on) "已开启识别" else "已关闭识别", "识别开关没有保存成功") { it.editRecognize { r -> r.copy(enabled = on) } } },
                    modifier = Modifier.testTag("settings_recognize"),
                )
                SwitchRow(
                    title = "把识别结果提取为独立行",
                    subtitle = "每条识别结果单独占一行",
                    checked = recognize.extract,
                    onCheckedChange = { on -> vm.update(if (on) "已开启提取" else "已关闭提取", "提取开关没有保存成功") { it.editRecognize { r -> r.copy(extract = on) } } },
                    modifier = Modifier.testTag("settings_extract"),
                )
                if (recognize.extract) {
                    TypeChips(
                        selected = recognize.extractTypes,
                        onToggle = { type ->
                            vm.update("提取类型已更新", "提取类型没有保存成功") {
                                it.editRecognize { r -> r.copy(extractTypes = if (type in r.extractTypes) r.extractTypes - type else r.extractTypes + type) }
                            }
                        },
                    )
                    // 自定义提取类型：启用的自定义「提取」规则也能作为独立行提取
                    val extractRules by vm.extractRules.collectAsState()
                    var showAddRule by remember { mutableStateOf(false) }
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("自定义提取类型", style = MaterialTheme.typography.labelMedium, color = c.inkSecondary, modifier = Modifier.weight(1f))
                            Text(
                                "＋ 新增",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.accentDeep,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showAddRule = true }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("settings_add_extract_type"),
                            )
                        }
                        if (extractRules.isEmpty()) {
                            Text("还没有。点「＋ 新增」用正则定义一类要提取的内容", style = MaterialTheme.typography.bodySmall, color = c.inkTertiary)
                        } else {
                            FlowRow(
                                Modifier.padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                extractRules.forEach { rule ->
                                    FilterChip(text = rule.name, selected = true, onClick = { onOpenRules() })
                                }
                            }
                        }
                    }
                    if (showAddRule) {
                        var ruleName by remember { mutableStateOf("") }
                        var ruleMatch by remember { mutableStateOf("") }
                        var ruleRegex by remember { mutableStateOf(true) }
                        AcrylicDialog(
                            onDismiss = { showAddRule = false },
                            title = "新增自定义提取类型",
                            text = "匹配到的内容会像内置类型一样提取成独立行。正则模式下，有括号会取第 1 个括号里的内容。",
                            actions = {
                                GlassButton("取消", onClick = { showAddRule = false }, modifier = Modifier.weight(1f))
                                GlassButton("添加", onClick = {
                                    val nm = ruleName.trim()
                                    val mt = ruleMatch
                                    if (nm.isEmpty()) {
                                        Toasts.error("先给提取类型起个名字")
                                    } else if (mt.isEmpty()) {
                                        Toasts.error("匹配内容不能为空")
                                    } else {
                                        if (ruleRegex) {
                                            val err = com.benyi.superpaste.domain.rules.SafeRegex.compileError(mt)
                                            if (err != null) {
                                                Toasts.error("正则有误：$err")
                                                return@GlassButton
                                            }
                                        }
                                        vm.addExtractRule(nm, mt, ruleRegex) { ok -> if (ok) showAddRule = false }
                                    }
                                }, modifier = Modifier.weight(1f).testTag("settings_extract_type_confirm"))
                            },
                        ) {
                            FormTextField(ruleName, { ruleName = it }, "名称", modifier = Modifier.fillMaxWidth(), placeholder = "比如：邀请码")
                            FormTextField(ruleMatch, { ruleMatch = it }, if (ruleRegex) "正则" else "匹配内容", modifier = Modifier.fillMaxWidth(), singleLine = false, maxLines = 3)
                            SwitchRow(title = "正则模式", subtitle = "关掉按字面文本匹配", checked = ruleRegex, onCheckedChange = { ruleRegex = it })
                        }
                    }
                }
                SwitchRow(
                    title = "手机号标准化",
                    subtitle = "输出里去掉 +86、空格、横杠，原始写法保留在实体信息里",
                    checked = recognize.phoneNormalize,
                    onCheckedChange = { on -> vm.update(if (on) "已开启手机号标准化" else "已关闭手机号标准化", "开关没有保存成功") { it.editRecognize { r -> r.copy(phoneNormalize = on) } } },
                    modifier = Modifier.testTag("settings_phone_normalize"),
                )
                if (recognize.phoneNormalize) {
                    Column(Modifier.padding(start = 16.dp)) {
                        SubSwitchRow("去掉 +86 或 86 前缀", recognize.phoneStrip86) { on ->
                            vm.update(if (on) "会去掉 +86 前缀" else "保留 +86 前缀", "没有保存成功") { it.editRecognize { r -> r.copy(phoneStrip86 = on) } }
                        }
                        SubSwitchRow("去掉空格", recognize.phoneStripSpaces) { on ->
                            vm.update(if (on) "会去掉手机号里的空格" else "保留手机号里的空格", "没有保存成功") { it.editRecognize { r -> r.copy(phoneStripSpaces = on) } }
                        }
                        SubSwitchRow("去掉横杠", recognize.phoneStripDashes) { on ->
                            vm.update(if (on) "会去掉手机号里的横杠" else "保留手机号里的横杠", "没有保存成功") { it.editRecognize { r -> r.copy(phoneStripDashes = on) } }
                        }
                    }
                }
            }
        }
        item(key = "records") {
            GlassCard {
                SectionTitle("记录")
                SwitchRow(
                    title = "重复内容自动去重",
                    subtitle = "关掉时，内容已经存在会先问你再决定",
                    checked = settings.dedupeRecords,
                    onCheckedChange = { on -> vm.update(if (on) "重复内容会自动跳过" else "遇到重复内容会先问你", "去重开关没有保存成功") { it.copy(dedupeRecords = on) } },
                    modifier = Modifier.testTag("settings_dedupe"),
                )
                SwitchRow(
                    title = "自动读取剪切板",
                    subtitle = "默认关闭。打开后，每次回到应用时，剪切板里变了的文本会自动读进输入区，点「撤销」可以还原",
                    checked = settings.autoReadClipboard,
                    onCheckedChange = { on -> vm.update(if (on) "已开启自动读取剪切板" else "已关闭自动读取剪切板", "开关没有保存成功") { it.copy(autoReadClipboard = on) } },
                    modifier = Modifier.testTag("settings_auto_clipboard"),
                )
            }
        }
        item(key = "appearance") {
            GlassCard {
                SectionTitle("外观")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            text = mode.label,
                            selected = settings.theme == mode,
                            onClick = { vm.setTheme(mode) },
                            modifier = Modifier.weight(1f).testTag("settings_theme_${mode.code}"),
                        )
                    }
                }
            }
        }
        item(key = "data") {
            GlassCard {
                SectionTitle("数据与隐私")
                val status = when (fileEncrypted) {
                    null -> "还没有生成数据库"
                    true -> "数据库文件已加密"
                    false -> "数据库文件未加密"
                }
                SwitchRow(
                    title = "本地加密",
                    subtitle = status,
                    checked = settings.encryptDb,
                    onCheckedChange = { pendingEncrypt = it },
                    enabled = busy == null,
                    modifier = Modifier.testTag("settings_encrypt"),
                )
                ActionRow("导出备份", "保存到你需要的位置，可以设密码", icon = Icons.Outlined.Download, onClick = { showExportDialog = true }, modifier = Modifier.testTag("settings_export"))
                ActionRow("导入备份", "合并或覆盖，覆盖前会自动留底", icon = Icons.Outlined.Upload, onClick = { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/*", "*/*")) }, modifier = Modifier.testTag("settings_import"))
                ActionRow("清空全部记录", "移入回收站", icon = Icons.Outlined.Delete, onClick = { confirmClearRecords = true }, danger = true, modifier = Modifier.testTag("settings_clear_records"))
                ActionRow("清空回收站", "永久删除", icon = Icons.Outlined.DeleteSweep, onClick = { confirmEmptyTrash = true }, danger = true, modifier = Modifier.testTag("settings_empty_trash"))
            }
        }
        item(key = "about") {
            GlassCard {
                SectionTitle("关于")
                Text("SuperPaste ${vm.appVersion()}", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    "所有清洗、识别、记录、搜索都在本机完成。应用没有申请联网权限，也没有引入任何联网的组件。" +
                        "剪切板只在你点「剪切板」、或打开自动读取开关时才会读。备份文件由你保管，不设密码就是明文，请妥善存放。",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
            }
        }
    }
}

/** 导出：先生成 JSON，要密码就整体加密，再写到用户选的位置 */
private suspend fun writeExport(context: android.content.Context, target: Uri, vm: SettingsViewModel, password: String?) {
    try {
        val json = vm.buildBackupJson()
        val bytes = if (password == null) json.toByteArray(Charsets.UTF_8) else BackupCrypto.encrypt(json.toByteArray(Charsets.UTF_8), password.toCharArray())
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(target, "wt")?.use { it.write(bytes) } ?: error("打不开保存位置")
        }
        Toasts.success(if (password == null) "备份已导出" else "加密备份已导出，请记好密码")
    } catch (e: Exception) {
        Toasts.error("导出失败：${e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName}")
    }
}

/** 带图标的一行操作 */
@Composable
private fun ActionRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    danger: Boolean = false,
) {
    val c = LocalAcrylicColors.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (danger) c.danger else c.ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (danger) c.danger else c.ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.inkTertiary, modifier = Modifier.size(20.dp))
    }
}

/** 提取类型的多选片：按内容宽度排列、自动换行，避免长短不一导致有的挤换行 */
@Composable
private fun TypeChips(selected: Set<EntityType>, onToggle: (EntityType) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EntityType.entries.forEach { type ->
            FilterChip(
                text = type.label,
                selected = type in selected,
                onClick = { onToggle(type) },
            )
        }
    }
}

/** 手机号标准化下面的小开关，缩进一层 */
@Composable
private fun SubSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow(title = title, checked = checked, onCheckedChange = onChange, modifier = Modifier.heightIn(min = 44.dp))
}
