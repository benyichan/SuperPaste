package com.benyi.superpaste.domain.pipeline

import com.benyi.superpaste.domain.model.CustomRule
import com.benyi.superpaste.domain.model.Entity
import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.FormatRequest
import com.benyi.superpaste.domain.model.FormatResult
import com.benyi.superpaste.domain.model.FormatSettings
import com.benyi.superpaste.domain.model.ResultLine
import com.benyi.superpaste.domain.model.RuleExecution
import com.benyi.superpaste.domain.model.RuleKind
import com.benyi.superpaste.domain.model.RuleScope
import com.benyi.superpaste.domain.model.RuleStatus
import com.benyi.superpaste.domain.model.RuleTiming
import com.benyi.superpaste.domain.model.RuleType
import com.benyi.superpaste.domain.model.Stages
import com.benyi.superpaste.domain.model.TabMode
import com.benyi.superpaste.domain.normalizer.TextNormalizer
import com.benyi.superpaste.domain.recognize.EntityRecognizer
import com.benyi.superpaste.domain.rules.PresetIds
import com.benyi.superpaste.domain.rules.PresetNames
import com.benyi.superpaste.domain.rules.RegexTimeoutException
import com.benyi.superpaste.domain.rules.RuleRunner
import com.benyi.superpaste.domain.rules.SpecialCharRules

/**
 * 清洗流水线。固定六阶段顺序执行，后执行的规则覆盖前面的结果：
 * 文本归一化 → 行级预处理 → 特殊字符清洗 → 实体识别 → 提取或分行 → 输出格式化。
 * 自定义规则按「执行时机」插进对应位置；限定识别类型的规则固定排在实体识别之后、提取之前。
 *
 * 本类是纯函数，不碰 Android 类，可在 JVM 单测里直接调用。
 * onProgress 回调 0–100 的进度；checkpoint 由调用方放协作取消检查。
 */
class FormatEngine {

    /** 流水线内部的一行：文本随规则变化，hits 记录动过它的规则名，entities 是最近一次识别结果（null = 已过期） */
    private class WorkLine(
        var text: String,
        val hits: MutableSet<String> = LinkedHashSet(),
        var entities: List<Entity>? = null,
        val extracted: Boolean = false,
    )

    fun format(
        request: FormatRequest,
        onProgress: (Int) -> Unit = {},
        checkpoint: () -> Unit = {},
    ): FormatResult {
        val started = System.nanoTime()
        val settings = request.settings
        val p = settings.preset
        val r = settings.recognize
        val summary = ArrayList<RuleExecution>()
        var order = 0

        fun report(pct: Int) {
            onProgress(pct.coerceIn(0, 100))
            checkpoint()
        }

        val rules = request.rules.filter { it.enabled }.sortedBy { it.orderIndex }

        // ---------- 阶段 0：预设之前的自定义规则，作用于最原始文本 ----------
        report(2)
        var text = request.original
        for (rule in rules) {
            if (rule.timing == RuleTiming.BEFORE_PRESET && rule.entityTypes.isEmpty()) {
                val applied = runRuleOnText(rule, text, order++)
                text = applied.first
                summary += applied.second
            }
        }

        // ---------- 阶段 1：文本归一化 ----------
        report(6)
        if (p.unifyNewlines) {
            val unified = TextNormalizer.unifyNewlines(text)
            text = unified.first
            summary += RuleExecution(order++, PresetIds.UNIFY_NEWLINES, PresetNames.UNIFY_NEWLINES, RuleKind.PRESET, ran(unified.second), unified.second, Stages.NORMALIZE)
        } else {
            summary += RuleExecution(order++, PresetIds.UNIFY_NEWLINES, PresetNames.UNIFY_NEWLINES, RuleKind.PRESET, RuleStatus.DISABLED, 0, Stages.NORMALIZE)
        }
        val spaces = TextNormalizer.normalizeVariantSpaces(text)
        text = spaces.first
        if (spaces.second > 0) {
            summary += RuleExecution(order++, "variant_spaces", "归一化变体空格", RuleKind.FIXED, RuleStatus.RAN, spaces.second, Stages.NORMALIZE)
        }
        var lines: List<WorkLine> = text.split('\n').map { WorkLine(it) }

        if (p.tabEnabled) {
            var hits = 0
            for (l in lines) {
                if (l.text.indexOf('\t') >= 0) {
                    hits += l.text.count { it == '\t' }
                    l.text = if (p.tabMode == TabMode.DELETE) l.text.replace("\t", "") else l.text.replace("\t", " ")
                    l.hits += PresetNames.TABS
                }
            }
            val mode = if (p.tabMode == TabMode.DELETE) "删除" else "转为空格"
            summary += RuleExecution(order++, PresetIds.TABS, PresetNames.TABS, RuleKind.PRESET, ran(hits), hits, Stages.NORMALIZE, mode)
        } else {
            summary += RuleExecution(order++, PresetIds.TABS, PresetNames.TABS, RuleKind.PRESET, RuleStatus.DISABLED, 0, Stages.NORMALIZE)
        }

        // ---------- 阶段 2：行级预处理 ----------
        var invisibleHits = 0
        var trimHits = 0
        var mergeHits = 0
        val total = lines.size
        var cursor = 0
        while (cursor < total) {
            val end = minOf(cursor + CHUNK_LINES, total)
            for (k in cursor until end) {
                val l = lines[k]
                if (p.removeInvisible) {
                    val removed = TextNormalizer.removeInvisible(l.text)
                    if (removed.second > 0) {
                        invisibleHits += removed.second
                        l.text = removed.first
                        l.hits += PresetNames.INVISIBLE
                    }
                }
                if (p.trimLines) {
                    val trimmed = l.text.trim()
                    if (trimmed.length != l.text.length) {
                        trimHits++
                        l.text = trimmed
                        l.hits += PresetNames.TRIM_LINES
                    }
                }
                if (p.mergeSpaces) {
                    val merged = TextNormalizer.mergeSpaces(l.text)
                    if (merged.second > 0) {
                        mergeHits += merged.second
                        l.text = merged.first
                        l.hits += PresetNames.MERGE_SPACES
                    }
                }
            }
            cursor = end
            report(8 + cursor * 18 / total)
        }
        report(26)
        summary += presetEntry(PresetIds.INVISIBLE, PresetNames.INVISIBLE, p.removeInvisible, invisibleHits, Stages.LINE_PREP, order++)
        summary += presetEntry(PresetIds.TRIM_LINES, PresetNames.TRIM_LINES, p.trimLines, trimHits, Stages.LINE_PREP, order++)
        summary += presetEntry(PresetIds.MERGE_SPACES, PresetNames.MERGE_SPACES, p.mergeSpaces, mergeHits, Stages.LINE_PREP, order++)

        // ---------- 阶段 3：特殊字符清洗（先处理空格，再处理引号） ----------
        var spaceDigitsHits = 0
        var quoteDigitsHits = 0
        cursor = 0
        while (cursor < total) {
            val end = minOf(cursor + CHUNK_LINES, total)
            for (k in cursor until end) {
                val l = lines[k]
                if (p.spacesAroundDigits) {
                    val cleaned = SpecialCharRules.trimSpacesAroundDigits(l.text, p.digitMinLength)
                    if (cleaned.second > 0) {
                        spaceDigitsHits += cleaned.second
                        l.text = cleaned.first
                        l.hits += PresetNames.SPACES_DIGITS
                    }
                }
                if (p.quotesAroundDigits) {
                    val cleaned = SpecialCharRules.stripQuotesAroundDigits(l.text, p.digitMinLength)
                    if (cleaned.second > 0) {
                        quoteDigitsHits += cleaned.second
                        l.text = cleaned.first
                        l.hits += PresetNames.QUOTES_DIGITS
                    }
                }
            }
            cursor = end
            report(26 + cursor * 14 / total)
        }
        report(40)
        summary += presetEntry(PresetIds.SPACES_DIGITS, PresetNames.SPACES_DIGITS, p.spacesAroundDigits, spaceDigitsHits, Stages.SPECIAL, order++)
        summary += presetEntry(PresetIds.QUOTES_DIGITS, PresetNames.QUOTES_DIGITS, p.quotesAroundDigits, quoteDigitsHits, Stages.SPECIAL, order++)

        // ---------- 预设之后的自定义规则 ----------
        report(44)
        for (rule in rules) {
            if (rule.timing == RuleTiming.AFTER_PRESET && rule.entityTypes.isEmpty()) {
                // 实体提取开关也开着时，自定义提取结果要「追加」而非「替换」原文行，
                // 否则原文里的网址、手机号等会在规则执行阶段被抹掉，后面实体识别就找不到了。
                val append = r.enabled && r.extract
                val applied = applyRule(rule, lines, null, order++, Stages.SPECIAL, appendExtract = append)
                lines = applied.first
                summary += applied.second
            }
        }

        // ---------- 阶段 4：实体识别 ----------
        val recognizer = EntityRecognizer(r, p.digitMinLength)
        report(56)
        if (r.enabled) {
            var recognized = 0
            var phoneChanged = 0
            val counts = LinkedHashMap<EntityType, Int>()
            cursor = 0
            while (cursor < lines.size) {
                val end = minOf(cursor + CHUNK_LINES, lines.size)
                for (k in cursor until end) {
                    val l = lines[k]
                    val ents = recognizer.recognize(l.text)
                    l.entities = ents
                    recognized += ents.size
                    for (e in ents) counts[e.type] = (counts[e.type] ?: 0) + 1
                    if (r.phoneNormalize && ents.any { it.type == EntityType.PHONE }) {
                        // 从右往左改写，这样左边实体的位置不受影响；改完原地更新实体，保留原始写法
                        var t = l.text
                        val updated = ents.toMutableList()
                        for (idx in ents.indices.reversed()) {
                            val e = ents[idx]
                            if (e.type == EntityType.PHONE && e.display != e.raw) {
                                t = t.replaceRange(e.start, e.end, e.display)
                                phoneChanged++
                                updated[idx] = e.copy(end = e.start + e.display.length)
                            }
                        }
                        if (t != l.text) {
                            l.text = t
                            l.hits += PresetNames.PHONE_NORMALIZE
                            l.entities = updated
                        }
                    }
                }
                cursor = end
                report(56 + cursor * 10 / lines.size)
            }
            summary += RuleExecution(
                order++, "recognize", "实体识别", RuleKind.RECOGNIZE, ran(recognized), recognized, Stages.RECOGNIZE,
                countsText(counts),
            )
            if (r.phoneNormalize) {
                summary += RuleExecution(order++, "phone_normalize", PresetNames.PHONE_NORMALIZE, RuleKind.RECOGNIZE, ran(phoneChanged), phoneChanged, Stages.RECOGNIZE)
            }
        } else {
            summary += RuleExecution(order++, "recognize", "实体识别", RuleKind.RECOGNIZE, RuleStatus.DISABLED, 0, Stages.RECOGNIZE)
        }

        // ---------- 限定识别类型的自定义规则：固定在识别之后、提取之前 ----------
        val restricted = rules.filter { it.entityTypes.isNotEmpty() }
        if (restricted.isNotEmpty()) {
            report(68)
            for (rule in restricted) {
                val applied = applyRule(rule, lines, recognizer, order++, Stages.RECOGNIZE)
                lines = applied.first
                summary += applied.second
            }
        }

        // ---------- 阶段 5：按选择提取为独立行 ----------
        val extracted = r.enabled && r.extract
        if (extracted) {
            report(74)
            val selected = r.extractTypes intersect r.types
            val picked = ArrayList<WorkLine>()
            for (l in lines) {
                // 自定义「提取」规则产出的行要保留：它们不是标准实体（比如邀请码、订单号），
                // 不能被实体提取阶段当成「没有实体」过滤掉，否则规则明明命中却一行不剩。
                if (l.extracted) {
                    picked += l
                    continue
                }
                val ents = l.entities ?: recognizer.recognize(l.text).also { l.entities = it }
                for (e in ents.filter { it.type in selected }) {
                    picked += WorkLine(e.display, (l.hits + e.ruleName).toMutableSet(), listOf(e), extracted = true)
                }
            }
            lines = picked
        }
        report(80)

        // ---------- 阶段 6：输出格式化 ----------
        for (rule in rules) {
            if (rule.timing == RuleTiming.FINAL && rule.entityTypes.isEmpty()) {
                val applied = applyRule(rule, lines, null, order++, Stages.OUTPUT)
                lines = applied.first
                summary += applied.second
            }
        }
        if (p.dropBlankLines) {
            val before = lines.size
            lines = lines.filter { it.text.isNotBlank() }
            summary += presetEntry(PresetIds.DROP_BLANK, PresetNames.DROP_BLANK, true, before - lines.size, Stages.OUTPUT, order++)
        } else {
            summary += presetEntry(PresetIds.DROP_BLANK, PresetNames.DROP_BLANK, false, 0, Stages.OUTPUT, order++)
        }
        if (p.dedupeLines) {
            val seen = HashSet<String>()
            val kept = ArrayList<WorkLine>()
            for (l in lines) if (seen.add(l.text)) kept += l
            summary += presetEntry(PresetIds.DEDUPE, PresetNames.DEDUPE, true, lines.size - kept.size, Stages.OUTPUT, order++)
            lines = kept
        } else {
            summary += presetEntry(PresetIds.DEDUPE, PresetNames.DEDUPE, false, 0, Stages.OUTPUT, order++)
        }
        if (p.trimLines) {
            for (l in lines) {
                val trimmed = l.text.trim()
                if (trimmed.length != l.text.length) {
                    l.text = trimmed
                    l.entities = null
                }
            }
        }

        // ---------- 收尾：补算过期的识别结果，统计 ----------
        report(90)
        val finalCounts = LinkedHashMap<EntityType, Int>()
        EntityType.entries.forEach { finalCounts[it] = 0 }
        var resultLength = 0
        cursor = 0
        while (cursor < lines.size) {
            val end = minOf(cursor + CHUNK_LINES, lines.size)
            for (k in cursor until end) {
                val l = lines[k]
                if (l.entities == null) l.entities = if (r.enabled) recognizer.recognize(l.text) else emptyList()
                for (e in l.entities!!) finalCounts[e.type] = (finalCounts[e.type] ?: 0) + 1
                resultLength += l.text.length + 1
            }
            cursor = end
            report(90 + cursor * 10 / lines.size)
        }
        report(100)

        val resultLines = lines.map { ResultLine(it.text, it.entities ?: emptyList(), it.hits.toList(), it.extracted) }
        val durationMs = (System.nanoTime() - started) / 1_000_000
        return FormatResult(
            original = request.original,
            lines = resultLines,
            summary = summary,
            durationMs = durationMs,
            entityCounts = finalCounts,
            extracted = extracted,
            originalLength = request.original.length,
            resultLength = maxOf(0, resultLength - 1),
            settings = settings,
        )
    }

    private fun presetEntry(id: String, name: String, enabled: Boolean, hits: Int, stage: Int, order: Int): RuleExecution =
        if (enabled) RuleExecution(order, id, name, RuleKind.PRESET, ran(hits), hits, stage)
        else RuleExecution(order, id, name, RuleKind.PRESET, RuleStatus.DISABLED, 0, stage)

    private fun ran(hits: Int): RuleStatus = if (hits > 0) RuleStatus.RAN else RuleStatus.NO_MATCH

    private fun countsText(counts: Map<EntityType, Int>): String =
        if (counts.isEmpty()) "" else counts.entries.joinToString(" · ") { "${it.key.label} ${it.value}" }

    /** 作用在整段文本上（预设之前的规则走这里） */
    private fun runRuleOnText(rule: CustomRule, text: String, order: Int): Pair<String, RuleExecution> {
        return try {
            var hits = 0
            val out = when {
                rule.type == RuleType.EXTRACT -> {
                    val found = if (rule.scope == RuleScope.LINE) {
                        text.split('\n').flatMap { RuleRunner.extractFromLine(rule, it) }
                    } else {
                        RuleRunner.extractFromWhole(rule, text)
                    }
                    hits = found.size
                    found.joinToString("\n")
                }
                rule.scope == RuleScope.LINE -> text.split('\n').joinToString("\n") {
                    val o = RuleRunner.applyToLine(rule, it)
                    hits += o.hits
                    o.text
                }
                else -> RuleRunner.applyToWhole(rule, text).also { hits = it.hits }.text
            }
            out to RuleExecution(order, rule.id, rule.name, RuleKind.CUSTOM, ran(hits), hits, Stages.PRE)
        } catch (e: RegexTimeoutException) {
            text to RuleExecution(order, rule.id, rule.name, RuleKind.CUSTOM, RuleStatus.FAILED, 0, Stages.PRE, "执行超时（${rule.timeoutMs}ms），已跳过")
        } catch (e: Exception) {
            text to RuleExecution(order, rule.id, rule.name, RuleKind.CUSTOM, RuleStatus.FAILED, 0, Stages.PRE, "执行出错（${e.javaClass.simpleName}），已跳过")
        }
    }

    /** 作用在当前行列表上，返回新的行列表和这条规则的执行记录 */
    private fun applyRule(
        rule: CustomRule,
        lines: List<WorkLine>,
        recognizer: EntityRecognizer?,
        order: Int,
        stage: Int,
        appendExtract: Boolean = false,
    ): Pair<List<WorkLine>, RuleExecution> {
        return try {
            if (rule.type == RuleType.EXTRACT) {
                val found = ArrayList<Pair<String, Set<String>>>()
                when {
                    rule.entityTypes.isNotEmpty() -> for (l in lines) {
                        val spans = entitySpans(rule, l, recognizer)
                        if (spans.isEmpty()) continue
                        for (m in RuleRunner.extractWithinSpans(rule, l.text, spans)) found += m to l.hits
                    }
                    rule.scope == RuleScope.LINE -> for (l in lines) {
                        for (m in RuleRunner.extractFromLine(rule, l.text)) found += m to l.hits
                    }
                    else -> {
                        val joined = lines.joinToString("\n") { it.text }
                        val all = lines.flatMap { it.hits }.toSet()
                        for (m in RuleRunner.extractFromWhole(rule, joined)) found += m to all
                    }
                }
                val newLines = found.map { (m, h) -> WorkLine(m, (h + rule.name).toMutableSet(), extracted = true) }
                // 追加模式：原文行保留，提取结果加在后面，让实体识别阶段还能看到原文里的网址等
                val result = if (appendExtract) lines + newLines else newLines
                result to RuleExecution(order, rule.id, rule.name, RuleKind.CUSTOM, ran(found.size), found.size, stage)
            } else {
                var hits = 0
                val result: List<WorkLine> = when {
                    rule.entityTypes.isNotEmpty() -> {
                        for (l in lines) {
                            val spans = entitySpans(rule, l, recognizer)
                            if (spans.isEmpty()) continue
                            val o = RuleRunner.applyWithinSpans(rule, l.text, spans)
                            if (o.hits > 0) {
                                hits += o.hits
                                if (o.text != l.text) {
                                    l.text = o.text
                                    l.entities = null
                                }
                                l.hits += rule.name
                            }
                        }
                        lines
                    }
                    rule.scope == RuleScope.LINE -> {
                        for (l in lines) {
                            val o = RuleRunner.applyToLine(rule, l.text)
                            if (o.hits > 0) {
                                hits += o.hits
                                if (o.text != l.text) {
                                    l.text = o.text
                                    l.entities = null
                                }
                                l.hits += rule.name
                            }
                        }
                        lines
                    }
                    else -> {
                        val joined = lines.joinToString("\n") { it.text }
                        val o = RuleRunner.applyToWhole(rule, joined)
                        hits = o.hits
                        if (o.hits > 0 && o.text != joined) {
                            val pieces = o.text.split('\n')
                            if (pieces.size == lines.size) {
                                lines.forEachIndexed { i, l ->
                                    if (l.text != pieces[i]) {
                                        l.text = pieces[i]
                                        l.entities = null
                                        l.hits += rule.name
                                    }
                                }
                                lines
                            } else {
                                pieces.map { WorkLine(it, mutableSetOf(rule.name)) }
                            }
                        } else {
                            lines
                        }
                    }
                }
                result to RuleExecution(order, rule.id, rule.name, RuleKind.CUSTOM, ran(hits), hits, stage)
            }
        } catch (e: RegexTimeoutException) {
            lines to RuleExecution(order, rule.id, rule.name, RuleKind.CUSTOM, RuleStatus.FAILED, 0, stage, "执行超时（${rule.timeoutMs}ms），已跳过")
        } catch (e: Exception) {
            lines to RuleExecution(order, rule.id, rule.name, RuleKind.CUSTOM, RuleStatus.FAILED, 0, stage, "执行出错（${e.javaClass.simpleName}），已跳过")
        }
    }

    /** 限定识别类型时，规则只在这些实体片段里生效 */
    private fun entitySpans(rule: CustomRule, line: WorkLine, recognizer: EntityRecognizer?): List<IntRange> {
        val r = recognizer ?: return emptyList()
        val ents = line.entities ?: r.recognize(line.text).also { line.entities = it }
        return ents.filter { it.type in rule.entityTypes }.map { it.start until it.end }
    }

    companion object {
        /** 大文本分块处理的块大小（行数） */
        const val CHUNK_LINES = 1000

        /** 超过这个字数或行数就按大文本处理，界面显示进度 */
        const val LARGE_TEXT_CHARS = 50_000
        const val LARGE_TEXT_LINES = 2_000

        fun isLarge(text: String): Boolean =
            text.length > LARGE_TEXT_CHARS || text.count { it == '\n' } + 1 > LARGE_TEXT_LINES
    }
}
