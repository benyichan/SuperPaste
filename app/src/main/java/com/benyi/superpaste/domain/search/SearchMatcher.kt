package com.benyi.superpaste.domain.search

/**
 * 搜索匹配的纯函数。
 * 匹配规则：搜索词按空白拆成若干项，每一项都要命中才算命中；
 * 单项命中 = 原文包含它（不分大小写），或「压缩形式」包含它的压缩形式。
 * 压缩形式只保留数字和字母，所以 1381234 能搜到 138-1234-5678，qq.com 能搜到邮箱。
 */
object SearchMatcher {

    fun escapeLike(text: String): String {
        val sb = StringBuilder(text.length + 4)
        for (ch in text) {
            if (ch == '\\' || ch == '%' || ch == '_') sb.append('\\')
            sb.append(ch)
        }
        return sb.toString()
    }

    fun compact(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch.isDigit() || ch in 'a'..'z' || ch in 'A'..'Z') sb.append(ch)
        }
        return sb.toString()
    }

    fun terms(query: String): List<String> =
        query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** 空搜索词视为全部命中 */
    fun matches(text: String, compactText: String, query: String): Boolean {
        val ts = terms(query)
        if (ts.isEmpty()) return true
        return ts.all { t -> containsIgnoreCase(text, t) || containsCompact(compactText, t) }
    }

    private fun containsCompact(compactText: String, term: String): Boolean {
        val c = compact(term)
        return c.isNotEmpty() && compactText.contains(c)
    }

    /** 找出搜索词各项在文本里的全部出现位置，用来做高亮 */
    fun highlightRanges(text: String, query: String): List<IntRange> {
        val out = ArrayList<IntRange>()
        for (t in terms(query)) {
            var i = indexOfIgnoreCase(text, t, 0)
            while (i >= 0) {
                out += i until (i + t.length)
                i = indexOfIgnoreCase(text, t, i + t.length)
            }
        }
        return out.sortedBy { it.first }
    }

    private fun containsIgnoreCase(text: String, term: String): Boolean = indexOfIgnoreCase(text, term, 0) >= 0

    /** 不用 lowercase() 再 indexOf，避免个别字符转小写后长度变化导致下标错位 */
    private fun indexOfIgnoreCase(text: String, term: String, from: Int): Int {
        if (term.isEmpty()) return -1
        val last = text.length - term.length
        var i = maxOf(0, from)
        while (i <= last) {
            if (text.regionMatches(i, term, 0, term.length, ignoreCase = true)) return i
            i++
        }
        return -1
    }
}
