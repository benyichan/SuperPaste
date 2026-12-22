package com.benyi.superpaste.domain.rules

/** 九条预设规则的稳定 id */
object PresetIds {
    const val UNIFY_NEWLINES = "unify_newlines"
    const val TABS = "tabs"
    const val INVISIBLE = "invisible"
    const val TRIM_LINES = "trim_lines"
    const val MERGE_SPACES = "merge_spaces"
    const val SPACES_DIGITS = "spaces_digits"
    const val QUOTES_DIGITS = "quotes_digits"
    const val DROP_BLANK = "drop_blank"
    const val DEDUPE = "dedupe"
}

/** 预设规则在摘要和行内「命中规则」里显示的名字 */
object PresetNames {
    const val UNIFY_NEWLINES = "统一换行符"
    const val TABS = "制表符处理"
    const val INVISIBLE = "删除零宽与不可见字符"
    const val TRIM_LINES = "去除行首尾空白"
    const val MERGE_SPACES = "合并连续空格"
    const val SPACES_DIGITS = "删除数字串前后空格"
    const val QUOTES_DIGITS = "删除数字串前后引号"
    const val DROP_BLANK = "丢弃纯空白行"
    const val DEDUPE = "去除重复行"
    const val PHONE_NORMALIZE = "手机号标准化"
}

/** 识别规则的名字，同时作为实体的命中规则名 */
object RecognizeNames {
    const val PHONE = "手机号识别"
    const val EMAIL = "邮箱识别"
    const val URL = "URL 识别"
    const val DIGITS = "数字串识别"
    const val DATE = "日期识别"
}

/** 预设规则的展示信息，顺序与流水线中的执行顺序一致 */
data class PresetInfo(
    val id: String,
    val name: String,
    val description: String,
)

object Presets {
    val ALL: List<PresetInfo> = listOf(
        PresetInfo(PresetIds.UNIFY_NEWLINES, PresetNames.UNIFY_NEWLINES, "把 \\r\\n、\\r 等各种换行写法统一成一种"),
        PresetInfo(PresetIds.TABS, PresetNames.TABS, "删除制表符，或转成空格"),
        PresetInfo(PresetIds.INVISIBLE, PresetNames.INVISIBLE, "零宽空格、BOM、软连字符、bidi 控制符等"),
        PresetInfo(PresetIds.TRIM_LINES, PresetNames.TRIM_LINES, "只动每一行的两头，行内不动"),
        PresetInfo(PresetIds.MERGE_SPACES, PresetNames.MERGE_SPACES, "连续两个及以上的空格合并成一个"),
        PresetInfo(PresetIds.SPACES_DIGITS, PresetNames.SPACES_DIGITS, "两侧紧邻的也是数字时不合并"),
        PresetInfo(PresetIds.QUOTES_DIGITS, PresetNames.QUOTES_DIGITS, "中英文引号都认，常见于表格导出的文本"),
        PresetInfo(PresetIds.DROP_BLANK, PresetNames.DROP_BLANK, "默认丢弃；可在结果区一键改为保留"),
        PresetInfo(PresetIds.DEDUPE, PresetNames.DEDUPE, "内容完全相同的行只留第一条，默认关闭"),
    )

    fun nameOf(id: String): String? = ALL.firstOrNull { it.id == id }?.name
}
