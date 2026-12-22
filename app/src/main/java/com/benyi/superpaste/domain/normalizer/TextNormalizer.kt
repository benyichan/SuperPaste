package com.benyi.superpaste.domain.normalizer

/**
 * 文本归一化与行级清洗的纯函数集合。
 * 所有函数都不修改入参，返回新字符串和命中数。
 */
object TextNormalizer {

    /** 各种换行写法：CRLF、CR、垂直制表、换页、NEL、行分隔符、段分隔符 */
    private val NEWLINE_RE = Regex("\r\n|[\r\u000B\u000C\u0085\u2028\u2029]")

    /** 外形像空格、但不是普通空格的字符，统一成普通空格 */
    private const val VARIANT_SPACES = "\u00A0\u1680\u2000\u2001\u2002\u2003\u2004\u2005\u2006\u2007\u2008\u2009\u200A\u202F\u205F\u3000"

    /** 零宽字符与不可见字符：控制符、软连字符、 bidi 控制符、各种零宽符、空白占位符 */
    private const val INVISIBLE_CHARS =
        "\u0000\u0001\u0002\u0003\u0004\u0005\u0006\u0007\u0008\u000E\u000F" +
            "\u0010\u0011\u0012\u0013\u0014\u0015\u0016\u0017\u0018\u0019\u001A\u001B\u001C\u001D\u001E\u001F" +
            "\u007F\u0080\u0081\u0082\u0083\u0084\u0085\u0086\u0087\u0088\u0089\u008A\u008B\u008C\u008D\u008E\u008F" +
            "\u0090\u0091\u0092\u0093\u0094\u0095\u0096\u0097\u0098\u0099\u009A\u009B\u009C\u009D\u009E\u009F" +
            "\u00AD\u034F\u061C\u115F\u1160\u180E" +
            "\u200B\u200C\u200D\u200E\u200F" +
            "\u202A\u202B\u202C\u202D\u202E" +
            "\u2060\u2061\u2062\u2063\u2064\u2066\u2067\u2068\u2069\u206A\u206B\u206C\u206D\u206E\u206F" +
            "\u2800\u3164\uFEFF\uFFA0"

    private val invisibleSet = INVISIBLE_CHARS.toSet()

    private val MERGE_SPACES_RE = Regex(" {2,}")

    /** 把各种换行写法统一成 \n。返回（新文本，替换次数）。 */
    fun unifyNewlines(text: String): Pair<String, Int> {
        var count = 0
        val out = NEWLINE_RE.replace(text) {
            count++
            "\n"
        }
        return out to count
    }

    /** 把变体空格统一成普通空格。返回（新文本，替换次数）。 */
    fun normalizeVariantSpaces(text: String): Pair<String, Int> {
        var count = 0
        for (ch in text) {
            if (isVariantSpace(ch)) count++
        }
        if (count == 0) return text to 0
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(if (isVariantSpace(ch)) ' ' else ch)
        }
        return sb.toString() to count
    }

    private fun isVariantSpace(ch: Char): Boolean = ch != ' ' && ch != '\n' && ch != '\t' && VARIANT_SPACES.indexOf(ch) >= 0

    /** 删除零宽与不可见字符（制表符和换行不在此处理）。返回（新字符串，删除的字符数）。 */
    fun removeInvisible(text: String): Pair<String, Int> {
        var count = 0
        for (ch in text) {
            if (ch in invisibleSet) count++
        }
        if (count == 0) return text to 0
        val sb = StringBuilder(text.length - count)
        for (ch in text) {
            if (ch !in invisibleSet) sb.append(ch)
        }
        return sb.toString() to count
    }

    /** 把连续两个及以上的空格合并成一个。返回（新字符串，合并的处数）。 */
    fun mergeSpaces(text: String): Pair<String, Int> {
        if (text.indexOf("  ") < 0) return text to 0
        var count = 0
        val out = MERGE_SPACES_RE.replace(text) {
            count++
            " "
        }
        return out to count
    }

    /** 测试与规则页用：判断某字符是否属于会被删除的不可见字符 */
    fun isInvisible(ch: Char): Boolean = ch in invisibleSet
}
