package com.benyi.superpaste.vm

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.Entity
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatRequest
import com.benyi.superpaste.domain.model.FormatResult
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.ResultLine
import com.benyi.superpaste.domain.pipeline.FormatEngine
import com.benyi.superpaste.domain.pipeline.SampleText
import com.benyi.superpaste.domain.pipeline.TrialDiff
import com.benyi.superpaste.domain.settings.AppSettings
import com.benyi.superpaste.platform.ClipboardGateway
import com.benyi.superpaste.platform.ClipboardRead
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.components.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 结果区「提取」入口的选中项。实体类型用预置项，自定义规则用 ruleId */
data class ExtractSelection(
    val label: String,
    /** 选中的实体类型；null 表示不按类型提取 */
    val types: Set<EntityType>? = null,
    /** 选中的自定义提取规则 id；null 表示不按规则提取 */
    val ruleId: String? = null,
)

/** 常用实体类型提取项 */
val ENTITY_EXTRACTS = listOf(
    ExtractSelection("跟随设置"),
    ExtractSelection("不提取", types = emptySet()),
    ExtractSelection("只留手机号", types = setOf(EntityType.PHONE)),
    ExtractSelection("只留邮箱", types = setOf(EntityType.EMAIL)),
    ExtractSelection("只留网址", types = setOf(EntityType.URL)),
    ExtractSelection("全部实体", types = EntityType.ALL),
)

data class CleanUiState(
    val input: String = "",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val result: FormatResult? = null,
    /** 还能撤销几步格式化 */
    val formatDepth: Int = 0,
    val busy: Boolean = false,
    /** 大文本处理进度 0–100，不是大文本时为 null */
    val progress: Int? = null,
    /** null 跟随设置；true 保留空行 */
    val keepBlank: Boolean? = null,
    val extract: ExtractSelection = ENTITY_EXTRACTS[0],
    val selecting: Boolean = false,
    val selection: Set<Int> = emptySet(),
    val summaryExpanded: Boolean = false,
    /** 结果行数超过阈值时默认折叠，展开后显示全部 */
    val resultExpanded: Boolean = false,
    /** 当前结果里已经记录过的行号 */
    val recorded: Set<Int> = emptySet(),
    val duplicatePrompt: DuplicatePrompt? = null,
    val entityPopup: EntityPopup? = null,
) {
    val resultLines: List<ResultLine> get() = result?.lines.orEmpty()
    val stale: Boolean get() = result != null && input.isNotBlank() && input != result.original
}

/** 有内容已在记录里，等用户决定 */
data class DuplicatePrompt(val lines: List<ResultLine>, val existing: Int)

/** 点中实体后弹出的小卡 */
data class EntityPopup(val lineIndex: Int, val entity: Entity)

/** 试运行的产物：对比页要的全部东西 */
class TrialData(val original: String, val result: FormatResult, val rows: List<TrialDiff.Row>)

class CleanViewModel : ViewModel() {

    private val engine = FormatEngine()

    private val _state = MutableStateFlow(CleanUiState())
    val state: StateFlow<CleanUiState> = _state.asStateFlow()

    /** 试运行结果；对比页关掉后清空 */
    var trial: TrialData? = null
        private set

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private val formatHistory = ArrayDeque<FormatResult>()
    private var lastEditAt = 0L

    /** 每发起一次格式化加一；旧任务发现编号对不上就自己退出 */
    private var generation = 0

    /** 自动读取时用来判断「内容变了没」 */
    private var lastAutoRead: String? = null

    /** 应用自己刚复制出去的文本，自动读取时跳过它 */
    private var lastCopiedOut: String? = null

    // ---------- 输入区 ----------

    /** 输入框每改一个字都会调；连续输入在 [EDIT_COALESCE_MS] 内合并成一步撤销 */
    fun onInputChange(text: String) {
        val current = _state.value
        if (text == current.input) return
        val now = System.currentTimeMillis()
        if (now - lastEditAt > EDIT_COALESCE_MS || undoStack.isEmpty()) {
            pushUndo(current.input)
            redoStack.clear()
        }
        lastEditAt = now
        _state.update { it.copy(input = text, canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_state.value.input)
        lastEditAt = 0L
        _state.update { it.copy(input = previous, canUndo = undoStack.isNotEmpty(), canRedo = true) }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_state.value.input)
        lastEditAt = 0L
        _state.update { it.copy(input = next, canUndo = true, canRedo = redoStack.isNotEmpty()) }
    }

    /** 清空输入与结果、撤销栈 */
    fun clearAll() {
        replaceWhole("")
        undoStack.clear()
        redoStack.clear()
        formatHistory.clear()
        _state.update {
            it.copy(
                result = null,
                formatDepth = 0,
                canUndo = false,
                canRedo = false,
                recorded = emptySet(),
                selection = emptySet(),
                selecting = false,
                resultExpanded = false,
            )
        }
        Toasts.success("已清空输入与清洗结果")
    }

    fun loadSample() {
        replaceWhole(SampleText.TEXT)
        Toasts.success("已载入示例文本")
    }

    /** 从系统分享、「处理文本」接进来的内容 */
    fun importExternal(text: String) = replaceWhole(text)

    fun readClipboard(context: Context) {
        when (val read = ClipboardGateway(context).read()) {
            is ClipboardRead.Text -> {
                replaceWhole(read.value)
                lastAutoRead = read.value
                Toasts.success("已从剪切板读取 ${formatSize(read.value.length)}")
            }

            ClipboardRead.Empty -> Toasts.info("剪切板里没有文本，先在别的应用里复制一段")
            ClipboardRead.Denied -> Toasts.error("系统没有允许读取剪切板，请保持 SuperPaste 在前台再试")
        }
    }

    /** 回到前台时调：开了自动读取、且剪切板内容跟上次不一样，才读进输入区 */
    fun onResumed(context: Context) {
        viewModelScope.launch {
            val settings = AppGraph.settings.snapshot()
            if (!settings.autoReadClipboard) return@launch
            val read = withContext(Dispatchers.IO) { ClipboardGateway(context).read() }
            val text = (read as? ClipboardRead.Text)?.value ?: return@launch
            if (text == lastAutoRead || text == lastCopiedOut || text == _state.value.input) return@launch
            lastAutoRead = text
            replaceWhole(text)
            Toasts.success("已自动读取剪切板，点「撤销」可还原原来的输入")
        }
    }

    private fun replaceWhole(text: String) {
        pushUndo(_state.value.input)
        redoStack.clear()
        lastEditAt = 0L
        _state.update { it.copy(input = text, canUndo = true, canRedo = false) }
    }

    private fun pushUndo(text: String) {
        undoStack.addLast(text)
        while (undoStack.size > UNDO_LIMIT) undoStack.removeFirst()
    }

    // ---------- 格式化 ----------

    fun format() = runFormat(publish = true)

    /** 只算不采用，算完通知调用方打开对比页 */
    fun runTrial(onReady: () -> Unit) = runFormat(publish = false, onReady = onReady)

    private fun runFormat(publish: Boolean, onReady: (() -> Unit)? = null) {
        val base = baseText()
        if (base.isBlank()) {
            Toasts.error("请先粘贴要清洗的文本")
            return
        }
        val gen = ++generation
        val ui = _state.value
        _state.update { it.copy(busy = true, progress = null) }
        viewModelScope.launch {
            try {
                val settings = AppGraph.settings.snapshot()
                val rules = effectiveRules(ui)
                val request = FormatRequest(base, effectiveSettings(settings, ui), rules)
                val result = withContext(Dispatchers.Default) {
                    engine.format(
                        request,
                        onProgress = { p -> publishProgress(gen, p) },
                        checkpoint = { if (generation != gen) throw Superseded() },
                    )
                }
                if (generation != gen) return@launch
                if (publish) {
                    adopt(result, push = true)
                    // 存一条清洗历史（最多 20 条，满了我成仓库里自动丢最旧的）
                    try {
                        AppGraph.cleanHistory.add(result)
                    } catch (e: Exception) {
                        // 历史写不进去不影响本次格式化结果
                    }
                    if (result.failedCount > 0) {
                        Toasts.error("${result.failedCount} 条规则执行失败，已跳过，详情见执行摘要")
                    } else {
                        Toasts.success("已格式化：${result.lines.size} 行 · ${result.durationMs}ms")
                    }
                } else {
                    val rows = withContext(Dispatchers.Default) {
                        TrialDiff.diff(
                            base.split('\n'),
                            result.lines.map { it.text },
                        )
                    }
                    trial = TrialData(base, result, rows)
                    onReady?.invoke()
                }
            } catch (e: Superseded) {
                // 被新的格式化取代，这一轮静默结束
            } catch (e: Exception) {
                Toasts.error("格式化失败：${reason(e)}")
            } finally {
                if (generation == gen) _state.update { it.copy(busy = false, progress = null) }
            }
        }
    }

    private fun publishProgress(gen: Int, value: Int) {
        if (generation != gen) return
        viewModelScope.launch { _state.update { if (generation == gen && it.progress != value) it.copy(progress = value) else it } }
    }

    private fun baseText(): String =
        _state.value.input.ifBlank { _state.value.result?.original ?: "" }

    /** 「保留空行」「提取」是结果区的临时开关，叠加在设置上 */
    private fun effectiveSettings(base: AppSettings, ui: CleanUiState): FormatSettings {
        val preset = ui.keepBlank?.let { keep -> base.format.preset.copy(dropBlankLines = !keep) } ?: base.format.preset
        val r = base.format.recognize
        val choice = ui.extract
        val recognize = when {
            // 按自定义规则提取：关掉标准实体提取，避免标准实体行混进来
            choice.ruleId != null -> r.copy(extract = false)
            choice.types == null -> r
            choice.types.isEmpty() -> r.copy(extract = false)
            else -> r.copy(enabled = true, types = r.types + choice.types, extract = true, extractTypes = choice.types)
        }
        return FormatSettings(preset, recognize)
    }

    /** 本次参与格式化的规则：选中了自定义提取项时，只保留那一条提取规则 */
    private suspend fun effectiveRules(ui: CleanUiState): List<CustomRule> {
        val all = AppGraph.rules.all()
        val ruleId = ui.extract.ruleId ?: return all
        val picked = all.firstOrNull { it.id == ruleId }
        return if (picked != null) listOf(picked.copy(enabled = true)) else all
    }

    /** 切换「保留空行」「提取」后按原文重跑；替换栈顶，不额外多一步可撤销 */
    private fun reflow() {
        val current = _state.value.result ?: return
        if (_state.value.busy) return
        val gen = ++generation
        val ui = _state.value
        val base = current.original
        _state.update { it.copy(busy = true, progress = null) }
        viewModelScope.launch {
            try {
                val settings = AppGraph.settings.snapshot()
                val rules = effectiveRules(ui)
                val result = withContext(Dispatchers.Default) {
                    engine.format(
                        FormatRequest(base, effectiveSettings(settings, ui), rules),
                        onProgress = { p -> publishProgress(gen, p) },
                        checkpoint = { if (generation != gen) throw Superseded() },
                    )
                }
                if (generation == gen) adopt(result, push = false)
            } catch (e: Superseded) {
                // 被新的格式化取代
            } catch (e: Exception) {
                Toasts.error("重新格式化失败：${reason(e)}")
            } finally {
                if (generation == gen) _state.update { it.copy(busy = false, progress = null) }
            }
        }
    }

    private fun adopt(result: FormatResult, push: Boolean) {
        if (!push && formatHistory.isNotEmpty()) formatHistory.removeLast()
        formatHistory.addLast(result)
        while (formatHistory.size > FORMAT_HISTORY_LIMIT) formatHistory.removeFirst()
        _state.update {
            it.copy(
                result = result,
                formatDepth = formatHistory.size,
                selection = emptySet(),
                selecting = false,
                recorded = emptySet(),
                resultExpanded = false,
            )
        }
    }

    fun undoFormat() {
        if (formatHistory.isEmpty()) return
        formatHistory.removeLast()
        _state.update {
            it.copy(
                result = formatHistory.lastOrNull(),
                formatDepth = formatHistory.size,
                selection = emptySet(),
                selecting = false,
                recorded = emptySet(),
            )
        }
        Toasts.success(if (formatHistory.isEmpty()) "已撤销格式化，回到未格式化状态" else "已撤销上一步格式化")
    }

    fun setKeepBlank(keep: Boolean?) {
        _state.update { it.copy(keepBlank = keep) }
        reflow()
    }

    fun setExtract(choice: ExtractSelection) {
        if (choice == _state.value.extract) return
        _state.update { it.copy(extract = choice) }
        reflow()
    }

    fun toggleSummary() = _state.update { it.copy(summaryExpanded = !it.summaryExpanded) }

    fun toggleResultExpanded() = _state.update { it.copy(resultExpanded = !it.resultExpanded) }

    // ---------- 复制 ----------

    fun copyLine(context: Context, index: Int) {
        val line = _state.value.resultLines.getOrNull(index) ?: return
        copyText(context, line.text.trim(), "已复制")
    }

    fun copyAll(context: Context) {
        val lines = _state.value.resultLines
        if (lines.isEmpty()) return
        copyText(context, lines.joinToString("\n") { it.text }, "已复制全部 ${lines.size} 行")
    }

    fun copySelected(context: Context) {
        val selection = _state.value.selection
        if (selection.isEmpty()) {
            Toasts.info("还没有选中任何一行")
            return
        }
        val lines = _state.value.resultLines
        copyText(context, selection.sorted().joinToString("\n") { lines[it].text.trim() }, "已复制选中的 ${selection.size} 行")
    }

    /** 任意文本写入剪切板并给出成功或失败提示。记录列表、搜索结果里的复制也走这里 */
    fun copyText(context: Context, text: String, okMessage: String) {
        if (ClipboardGateway(context).copy(text)) {
            lastCopiedOut = text
            Toasts.success(okMessage)
        } else {
            Toasts.error("复制失败：剪切板不可用")
        }
    }

    // ---------- 批量选择 ----------

    fun toggleSelecting() = _state.update { it.copy(selecting = !it.selecting, selection = emptySet()) }

    fun toggleSelected(index: Int) = _state.update {
        it.copy(selection = if (index in it.selection) it.selection - index else it.selection + index)
    }

    fun selectAll() = _state.update { it.copy(selection = it.resultLines.indices.toSet()) }

    fun longPress(index: Int) = _state.update { it.copy(selecting = true, selection = it.selection + index) }

    // ---------- 记录 ----------

    fun recordLine(index: Int) = recordLines(listOfNotNull(_state.value.resultLines.getOrNull(index)))

    fun recordAll() = recordLines(_state.value.resultLines)

    fun recordSelected() {
        val selection = _state.value.selection
        if (selection.isEmpty()) {
            Toasts.info("还没有选中任何一行")
            return
        }
        recordLines(selection.sorted().mapNotNull { _state.value.resultLines.getOrNull(it) })
    }

    fun resolveDuplicates(recordAnyway: Boolean) {
        val prompt = _state.value.duplicatePrompt ?: return
        _state.update { it.copy(duplicatePrompt = null) }
        viewModelScope.launch {
            try {
                val settings = AppGraph.settings.snapshot()
                finishRecord(prompt.lines, allowDuplicates = recordAnyway, settings = settings)
            } catch (e: Exception) {
                Toasts.error("记录失败：${reason(e)}")
            }
        }
    }

    fun dismissDuplicates() = _state.update { it.copy(duplicatePrompt = null) }

    private fun recordLines(lines: List<ResultLine>) {
        if (lines.isEmpty()) return
        viewModelScope.launch {
            try {
                val settings = AppGraph.settings.snapshot()
                val duplicates = AppGraph.records.findDuplicates(lines)
                if (duplicates.isNotEmpty() && !settings.dedupeRecords) {
                    _state.update { it.copy(duplicatePrompt = DuplicatePrompt(lines, duplicates.size)) }
                    return@launch
                }
                // 去重开关开着时直接跳过重复内容
                finishRecord(lines, allowDuplicates = false, settings = settings)
            } catch (e: Exception) {
                Toasts.error("记录失败：${reason(e)}")
            }
        }
    }

    private suspend fun finishRecord(lines: List<ResultLine>, allowDuplicates: Boolean, settings: AppSettings) {
        val source = sourceText()
        val summary = AppGraph.records.addLines(lines, source, settings, allowDuplicates)
        val recordedNow = _state.value.resultLines.withIndex()
            .filter { (_, line) -> lines.any { it === line } }
            .map { it.index }
            .toSet()
        _state.update { it.copy(recorded = it.recorded + recordedNow) }
        when {
            summary.added > 0 && summary.skipped > 0 -> Toasts.success("已记录 ${summary.added} 条，跳过 ${summary.skipped} 条重复")
            summary.added > 0 -> Toasts.success("已记录 ${summary.added} 条")
            summary.skipped > 0 -> Toasts.info("这些内容已经记录过，跳过 ${summary.skipped} 条")
            else -> Toasts.info("没有可记录的内容")
        }
    }

    /** 记录的「来源原文」：取这次结果对应的原文快照 */
    private fun sourceText(): String? =
        (_state.value.result?.original ?: _state.value.input).takeIf { it.isNotBlank() }

    // ---------- 实体小卡 ----------

    fun showEntity(lineIndex: Int, entity: Entity) = _state.update { it.copy(entityPopup = EntityPopup(lineIndex, entity)) }

    fun dismissEntity() = _state.update { it.copy(entityPopup = null) }

    /** 实体当前在结果里的写法（开了手机号标准化就是标准化后的） */
    fun entityText(popup: EntityPopup): String? {
        val line = _state.value.resultLines.getOrNull(popup.lineIndex) ?: return null
        val e = popup.entity
        return line.text.substring(e.start.coerceIn(0, line.text.length), e.end.coerceIn(0, line.text.length))
    }

    fun copyEntity(context: Context, popup: EntityPopup, raw: Boolean) {
        val text = if (raw) popup.entity.raw else entityText(popup) ?: return
        copyText(context, text, "已复制")
    }

    fun recordEntity(popup: EntityPopup) {
        val text = entityText(popup) ?: return
        dismissEntity()
        recordLines(listOf(ResultLine(text = text, entities = listOf(popup.entity))))
    }

    // ---------- 试运行 ----------

    fun adoptTrial() {
        trial?.let { adopt(it.result, push = true) }
        trial = null
        Toasts.success("已采用试运行结果")
    }

    /** 把一条清洗历史回填：原文进输入区，结果文本作为一组结果行展示 */
    fun applyHistory(original: String, resultText: String) {
        replaceWhole(original)
        val lines = if (resultText.isEmpty()) emptyList() else resultText.split('\n').map { ResultLine(it) }
        if (lines.isEmpty()) {
            _state.update { it.copy(result = null, formatDepth = 0) }
            formatHistory.clear()
            return
        }
        val restored = FormatResult(
            original = original,
            lines = lines,
            summary = emptyList(),
            durationMs = 0,
            entityCounts = emptyMap(),
            extracted = false,
            originalLength = original.length,
            resultLength = resultText.length,
            settings = _state.value.result?.settings ?: FormatSettings(),
        )
        formatHistory.clear()
        adopt(restored, push = false)
        Toasts.success("已回填 ${lines.size} 行")
    }

    fun discardTrial() {
        trial = null
    }

    private fun reason(e: Throwable): String = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

    companion object {
        private const val UNDO_LIMIT = 50
        private const val FORMAT_HISTORY_LIMIT = 50
        private const val EDIT_COALESCE_MS = 700L
    }

    /** 检查点发现这一轮已经被新的格式化取代时抛出 */
    private class Superseded : IllegalStateException("已被新的格式化取代")
}
