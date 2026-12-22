package com.benyi.superpaste.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.data.db.AppDatabase
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.domain.backup.BackupCodec
import com.benyi.superpaste.domain.backup.BackupData
import com.benyi.superpaste.domain.settings.AppSettings
import com.benyi.superpaste.domain.settings.ThemeMode
import com.benyi.superpaste.ui.components.Toasts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 设置页：所有开关的读写，加密切换，备份导出导入，清空 */
class SettingsViewModel : ViewModel() {

    val settings: StateFlow<AppSettings> = AppGraph.settings.settings
        .catch { emit(AppSettings()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    /** 正在做的耗时操作的名字；非空时界面挡住不让操作 */
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    /** 读库文件头得到的真实加密状态；null 表示还没有库文件 */
    private val _fileEncrypted = MutableStateFlow<Boolean?>(null)
    val fileEncrypted: StateFlow<Boolean?> = _fileEncrypted.asStateFlow()

    /** 自定义提取规则（启用中的），给「提取为独立行」做自定义类型用 */
    val extractRules: StateFlow<List<com.benyi.superpaste.domain.model.CustomRule>> = AppGraph.rules.rules
        .map { list -> list.filter { it.enabled && it.type == com.benyi.superpaste.domain.model.RuleType.EXTRACT } }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 新建一条自定义提取规则（名称 + 匹配内容/正则），成功返回 true */
    fun addExtractRule(name: String, match: String, regex: Boolean, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                AppGraph.rules.save(
                    com.benyi.superpaste.domain.model.CustomRule(
                        id = java.util.UUID.randomUUID().toString(),
                        name = name.trim(),
                        type = com.benyi.superpaste.domain.model.RuleType.EXTRACT,
                        regex = regex,
                        match = match,
                        scope = com.benyi.superpaste.domain.model.RuleScope.LINE,
                        timing = com.benyi.superpaste.domain.model.RuleTiming.AFTER_PRESET,
                        enabled = true,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                Toasts.success("已新增提取类型「${name.trim()}」")
                onDone(true)
            } catch (e: Exception) {
                Toasts.error("新增失败：${e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName}")
                onDone(false)
            }
        }
    }

    init {
        refreshFileState()
    }

    fun refreshFileState() {
        viewModelScope.launch {
            _fileEncrypted.value = withContext(Dispatchers.IO) { AppDatabase.isFileEncrypted(AppGraph.context()) }
        }
    }

    /** 启动自检留下的说明，看过一次就不再强调 */
    val startupIssue: String? get() = AppGraph.startupIssue

    fun clearStartupIssue() {
        AppGraph.clearStartupIssue()
    }

    fun setTheme(mode: ThemeMode) = update("主题已切换为${mode.label}", "主题没有保存成功") { it.copy(theme = mode) }

    fun update(ok: String, fail: String, transform: (AppSettings) -> AppSettings) = viewModelScope.launch {
        try {
            AppGraph.settings.update(transform)
            Toasts.success(ok)
        } catch (e: Exception) {
            Toasts.error("$fail：${reason(e)}")
        }
    }

    /** 切换本地加密：整库迁移，成功后才改开关 */
    fun migrateEncryption(toEncrypted: Boolean, onDone: (Boolean) -> Unit) {
        if (_busy.value != null) return
        _busy.value = if (toEncrypted) "正在加密数据库…" else "正在解除数据库加密…"
        viewModelScope.launch {
            try {
                val report = AppGraph.migrator.migrate(toEncrypted)
                AppGraph.settings.update { it.copy(encryptDb = toEncrypted) }
                val verb = if (toEncrypted) "已开启本地加密" else "已关闭本地加密"
                Toasts.success("$verb，${report.rowsCopied} 条数据已迁移")
                onDone(true)
            } catch (e: Exception) {
                Toasts.error("加密切换没有完成，已恢复到切换前的状态：${reason(e)}")
                onDone(false)
            } finally {
                _busy.value = null
                refreshFileState()
            }
        }
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        val version = AppGraph.context().packageManager.getPackageInfo(AppGraph.context().packageName, 0).versionName ?: ""
        BackupCodec.encode(AppGraph.records.exportData(version, AppGraph.settings.snapshot()))
    }

    /** 覆盖导入之前，在应用私有目录里留一份当前数据的 JSON，最多留 5 份 */
    suspend fun stashBeforeOverwrite(): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(AppGraph.context().noBackupFilesDir, "before-import").apply { mkdirs() }
            val file = File(dir, "before-import-${System.currentTimeMillis()}.json")
            val version = AppGraph.context().packageManager.getPackageInfo(AppGraph.context().packageName, 0).versionName ?: ""
            file.writeText(BackupCodec.encode(AppGraph.records.exportData(version, AppGraph.settings.snapshot())))
            dir.listFiles()?.sortedByDescending { it.name }?.drop(KEEP_STASHES)?.forEach { it.delete() }
            file
        }.getOrNull()
    }

    fun importBackup(data: BackupData, overwrite: Boolean, onDone: (RecordRepository.ImportSummary?) -> Unit) {
        if (_busy.value != null) return
        _busy.value = if (overwrite) "正在覆盖导入…" else "正在合并导入…"
        viewModelScope.launch {
            try {
                val summary = AppGraph.records.importData(data, overwrite)
                if (overwrite) {
                    // 覆盖模式连设置一起恢复；加密开关是本机状态，不跟着备份走
                    AppGraph.settings.update { current -> data.settings.copy(encryptDb = current.encryptDb) }
                }
                Toasts.success(
                    if (overwrite) "已覆盖导入 ${summary.records} 条记录" else "已合并导入 ${summary.records} 条记录" + if (summary.skipped > 0) "，${summary.skipped} 条已存在跳过" else "",
                )
                onDone(summary)
            } catch (e: Exception) {
                Toasts.error("导入没有完成，原有数据未被改动：${reason(e)}")
                onDone(null)
            } finally {
                _busy.value = null
            }
        }
    }

    fun clearAllRecords(onDone: () -> Unit) = viewModelScope.launch {
        try {
            val n = AppGraph.records.moveEverythingToTrash()
            Toasts.success(if (n == 0) "记录本来就是空的" else "已把 $n 条记录移入回收站")
            onDone()
        } catch (e: Exception) {
            Toasts.error("清空失败：${reason(e)}")
        }
    }

    fun emptyTrash(onDone: () -> Unit) = viewModelScope.launch {
        try {
            val n = AppGraph.records.emptyTrash()
            Toasts.success(if (n == 0) "回收站本来就是空的" else "回收站已清空，永久删除 $n 条")
            onDone()
        } catch (e: Exception) {
            Toasts.error("清空回收站失败：${reason(e)}")
        }
    }

    fun appVersion(): String = try {
        AppGraph.context().packageManager.getPackageInfo(AppGraph.context().packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    private fun reason(e: Throwable): String = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

    companion object {
        private const val KEEP_STASHES = 5
    }
}
