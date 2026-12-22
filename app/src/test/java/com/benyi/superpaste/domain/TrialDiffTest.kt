package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.pipeline.TrialDiff
import com.benyi.superpaste.domain.pipeline.TrialDiff.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrialDiffTest {

    private fun kinds(old: List<String>, new: List<String>) = TrialDiff.diff(old, new).map { it.kind }

    @Test
    fun 中间一行被改() {
        val rows = TrialDiff.diff(listOf("a", "b", "c"), listOf("a", "x", "c", "d"))
        assertEquals(listOf(Kind.SAME, Kind.CHANGED, Kind.SAME, Kind.ADDED), rows.map { it.kind })
        assertEquals("b", rows[1].old)
        assertEquals("x", rows[1].new)
    }

    @Test
    fun 删除与新增() {
        assertEquals(listOf(Kind.SAME, Kind.REMOVED, Kind.SAME), kinds(listOf("a", "b", "c"), listOf("a", "c")))
        assertEquals(listOf(Kind.ADDED, Kind.SAME), kinds(listOf("a"), listOf("z", "a")))
    }

    @Test
    fun 完全相同与都为空() {
        assertEquals(listOf(Kind.SAME, Kind.SAME), kinds(listOf("a", "b"), listOf("a", "b")))
        assertTrue(TrialDiff.diff(emptyList(), emptyList()).isEmpty())
        assertEquals(2, TrialDiff.count(TrialDiff.diff(emptyList(), listOf("a", "b")), Kind.ADDED))
    }

    @Test
    fun 超大列表退化成按下标对比() {
        val old = (1..4000).map { "行$it" }
        val new = old.toMutableList().also { it[3999] = "改了" }
        val rows = TrialDiff.diff(old, new)
        assertEquals(4000, rows.size)
        assertEquals(Kind.CHANGED, rows.last().kind)
    }
}
