package com.benyi.superpaste.domain.pipeline

/**
 * 试运行对比：对「当前结果」和「试运行结果」做逐行 diff。
 * 用最长公共子序列求出未变的行，中间夹着的删除行与新增行按顺序配成「修改」。
 */
object TrialDiff {

    enum class Kind(val label: String) {
        SAME("未变"),
        ADDED("新增"),
        REMOVED("删除"),
        CHANGED("修改"),
    }

    data class Row(val kind: Kind, val old: String?, val new: String?)

    /** 超过这个格数就不做 LCS，退化成按下标逐行对比，避免大文本占内存 */
    private const val MAX_CELLS = 9_000_000L

    fun diff(old: List<String>, new: List<String>): List<Row> {
        val n = old.size
        val m = new.size
        if (n == 0 && m == 0) return emptyList()
        if (n.toLong() * m.toLong() > MAX_CELLS) return simpleDiff(old, new)

        val w = m + 1
        val dp = IntArray((n + 1) * w)
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i * w + j] = if (old[i] == new[j]) dp[(i + 1) * w + j + 1] + 1
                else maxOf(dp[(i + 1) * w + j], dp[i * w + j + 1])
            }
        }

        val rows = ArrayList<Row>(maxOf(n, m))
        val removed = ArrayDeque<String>()
        val added = ArrayDeque<String>()

        fun flush() {
            while (removed.isNotEmpty() && added.isNotEmpty()) {
                rows += Row(Kind.CHANGED, removed.removeFirst(), added.removeFirst())
            }
            while (removed.isNotEmpty()) rows += Row(Kind.REMOVED, removed.removeFirst(), null)
            while (added.isNotEmpty()) rows += Row(Kind.ADDED, null, added.removeFirst())
        }

        var i = 0
        var j = 0
        while (i < n && j < m) {
            if (old[i] == new[j]) {
                flush()
                rows += Row(Kind.SAME, old[i], new[j])
                i++
                j++
            } else if (dp[(i + 1) * w + j] >= dp[i * w + j + 1]) {
                removed.addLast(old[i])
                i++
            } else {
                added.addLast(new[j])
                j++
            }
        }
        while (i < n) {
            removed.addLast(old[i])
            i++
        }
        while (j < m) {
            added.addLast(new[j])
            j++
        }
        flush()
        return rows
    }

    private fun simpleDiff(old: List<String>, new: List<String>): List<Row> {
        val rows = ArrayList<Row>(maxOf(old.size, new.size))
        val common = minOf(old.size, new.size)
        for (k in 0 until common) {
            rows += if (old[k] == new[k]) Row(Kind.SAME, old[k], new[k]) else Row(Kind.CHANGED, old[k], new[k])
        }
        for (k in common until old.size) rows += Row(Kind.REMOVED, old[k], null)
        for (k in common until new.size) rows += Row(Kind.ADDED, null, new[k])
        return rows
    }

    fun count(rows: List<Row>, kind: Kind): Int = rows.count { it.kind == kind }
}
