package com.benyi.superpaste.domain

import com.benyi.superpaste.domain.record.DuplicatePolicy
import com.benyi.superpaste.domain.record.RecordClassifier
import com.benyi.superpaste.domain.model.RecordType
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordClassifierTest {

    @Test
    fun 整行是手机号或邮箱() {
        assertEquals(RecordType.PHONE, RecordClassifier.classify("13812345678"))
        assertEquals(RecordType.PHONE, RecordClassifier.classify("  +86 138 1234 5678 "))
        assertEquals(RecordType.EMAIL, RecordClassifier.classify("a@b.com"))
    }

    @Test
    fun 含任一识别实体记为混合文本() {
        assertEquals(RecordType.MIXED, RecordClassifier.classify("张三 13812345678"))
        assertEquals(RecordType.MIXED, RecordClassifier.classify("https://example.com"))
        assertEquals(RecordType.MIXED, RecordClassifier.classify("3833204452999954661"))
        assertEquals(RecordType.MIXED, RecordClassifier.classify("2026-12-21"))
    }

    @Test
    fun 没有实体就是普通文本() {
        assertEquals(RecordType.TEXT, RecordClassifier.classify("你好 世界"))
        assertEquals(RecordType.TEXT, RecordClassifier.classify("   "))
        assertEquals(RecordType.TEXT, RecordClassifier.classify("共 123 件"))
    }

    @Test
    fun 重复记录的处理决定() {
        assertEquals(DuplicatePolicy.Decision.PROCEED, DuplicatePolicy.decide(0, true))
        assertEquals(DuplicatePolicy.Decision.SKIP, DuplicatePolicy.decide(2, true))
        assertEquals(DuplicatePolicy.Decision.ASK, DuplicatePolicy.decide(2, false))
    }
}
