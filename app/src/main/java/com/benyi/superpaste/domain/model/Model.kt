package com.benyi.superpaste.domain.model

/** 识别出的实体类型。code 是落库与备份用的稳定字符串，改名要走数据迁移。 */
enum class EntityType(val code: String, val label: String) {
    PHONE("phone", "手机号"),
    EMAIL("email", "邮箱"),
    URL("url", "URL"),
    DIGITS("digits", "数字串"),
    DATE("date", "日期");

    companion object {
        val ALL: Set<EntityType> = entries.toSet()

        fun fromCode(code: String?): EntityType? = entries.firstOrNull { it.code == code }

        fun fromCodes(codes: Collection<String>): Set<EntityType> = codes.mapNotNull { fromCode(it) }.toSet()
    }
}

/** 记录的自动类型 */
enum class RecordType(val code: String, val label: String) {
    PHONE("phone", "手机号"),
    EMAIL("email", "邮箱"),
    TEXT("text", "普通文本"),
    MIXED("mixed", "混合文本");

    companion object {
        fun fromCode(code: String?): RecordType? = entries.firstOrNull { it.code == code }
    }
}

/** 识别出的一条实体。start/end 是它在所在行文本里的下标区间（左闭右开）。 */
data class Entity(
    val type: EntityType,
    val start: Int,
    val end: Int,
    /** 原始写法 */
    val raw: String,
    /** 输出里显示的写法；开了手机号标准化时与 raw 不同 */
    val display: String,
    /** 命中的识别规则名 */
    val ruleName: String,
)

/** 自定义规则的三种类型 */
enum class RuleType(val label: String) {
    DELETE("删除"),
    REPLACE("替换"),
    EXTRACT("提取"),
}

/** 自定义规则的作用范围 */
enum class RuleScope(val label: String) {
    LINE("逐行"),
    WHOLE_TEXT("全文"),
}

/** 自定义规则的执行时机，也就是它相对预设规则的优先级 */
enum class RuleTiming(val label: String, val hint: String) {
    BEFORE_PRESET("预设之前", "在预设规则之前执行，处理最原始的文本"),
    AFTER_PRESET("预设之后", "在预设规则之后、实体识别之前执行"),
    FINAL("最后输出", "在输出格式化阶段处理最终行"),
}

const val DEFAULT_RULE_TIMEOUT_MS = 2000L

/** 一条自定义规则 */
data class CustomRule(
    val id: String,
    val name: String,
    val type: RuleType = RuleType.DELETE,
    /** true = 正则（高级模式），false = 字面文本 */
    val regex: Boolean = false,
    val match: String,
    val replace: String = "",
    val scope: RuleScope = RuleScope.LINE,
    /** 非空时只作用于这些类型的识别片段，此时固定在实体识别之后执行 */
    val entityTypes: Set<EntityType> = emptySet(),
    val timing: RuleTiming = RuleTiming.AFTER_PRESET,
    val enabled: Boolean = true,
    val timeoutMs: Long = DEFAULT_RULE_TIMEOUT_MS,
    val orderIndex: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/** 制表符的处理方式 */
enum class TabMode(val label: String) {
    DELETE("删除"),
    TO_SPACE("转为空格"),
}

/** 九条预设清洗规则的开关与选项 */
data class PresetSettings(
    val unifyNewlines: Boolean = true,
    val tabEnabled: Boolean = true,
    val tabMode: TabMode = TabMode.TO_SPACE,
    val removeInvisible: Boolean = true,
    val trimLines: Boolean = true,
    val mergeSpaces: Boolean = true,
    val spacesAroundDigits: Boolean = true,
    val quotesAroundDigits: Boolean = true,
    val dropBlankLines: Boolean = true,
    val dedupeLines: Boolean = false,
    /** 连续多少位数字才算「连续数字串」 */
    val digitMinLength: Int = DEFAULT_DIGIT_MIN_LENGTH,
) {
    companion object {
        const val MIN_DIGIT_MIN_LENGTH = 2
        const val MAX_DIGIT_MIN_LENGTH = 19
        const val DEFAULT_DIGIT_MIN_LENGTH = 5
    }
}

/** 实体识别与提取的开关 */
data class RecognizeSettings(
    /** 识别总开关：关掉后不高亮、不提取，依赖识别的自定义规则也不执行 */
    val enabled: Boolean = true,
    /** 参与识别的类型 */
    val types: Set<EntityType> = EntityType.ALL,
    /** 把识别结果提取为独立行 */
    val extract: Boolean = false,
    /** 提取哪些类型 */
    val extractTypes: Set<EntityType> = EntityType.ALL,
    /** 手机号标准化总开关 */
    val phoneNormalize: Boolean = false,
    val phoneStrip86: Boolean = true,
    val phoneStripSpaces: Boolean = true,
    val phoneStripDashes: Boolean = true,
)

/** 一次格式化用到的全部设置 */
data class FormatSettings(
    val preset: PresetSettings = PresetSettings(),
    val recognize: RecognizeSettings = RecognizeSettings(),
)

data class FormatRequest(
    val original: String,
    val settings: FormatSettings = FormatSettings(),
    val rules: List<CustomRule> = emptyList(),
)

/** 结果区的一行 */
data class ResultLine(
    val text: String,
    val entities: List<Entity> = emptyList(),
    /** 这一行被哪些规则改过或命中 */
    val hitRules: List<String> = emptyList(),
    /** 是否是提取出来的实体行 */
    val extracted: Boolean = false,
)

enum class RuleKind(val label: String) {
    PRESET("预设"),
    CUSTOM("自定义"),
    FIXED("固定步骤"),
    RECOGNIZE("识别"),
}

enum class RuleStatus {
    /** 执行了并且有命中 */
    RAN,
    /** 执行了但没有命中 */
    NO_MATCH,
    /** 没启用 */
    DISABLED,
    /** 执行失败，已跳过 */
    FAILED,
}

/** 执行摘要里的一条 */
data class RuleExecution(
    val order: Int,
    val id: String,
    val name: String,
    val kind: RuleKind,
    val status: RuleStatus,
    val hits: Int,
    val stage: Int,
    val message: String = "",
)

/** 一次格式化的完整产物 */
data class FormatResult(
    val original: String,
    val lines: List<ResultLine>,
    val summary: List<RuleExecution>,
    val durationMs: Long,
    val entityCounts: Map<EntityType, Int>,
    val extracted: Boolean,
    val originalLength: Int,
    val resultLength: Int,
    val settings: FormatSettings,
) {
    val entityTotal: Int get() = entityCounts.values.sum()
    val failedCount: Int get() = summary.count { it.status == RuleStatus.FAILED }
}

/** 流水线的阶段名，下标与 RuleExecution.stage 对应 */
object Stages {
    const val PRE = 0
    const val NORMALIZE = 1
    const val LINE_PREP = 2
    const val SPECIAL = 3
    const val RECOGNIZE = 4
    const val EXTRACT = 5
    const val OUTPUT = 6

    val NAMES = listOf(
        "预处理",
        "文本归一化",
        "行级预处理",
        "特殊字符清洗",
        "实体识别",
        "提取或分行",
        "输出格式化",
    )
}
