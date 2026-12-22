package com.benyi.superpaste.domain.record

import com.benyi.superpaste.domain.model.EntityType
import com.benyi.superpaste.domain.model.PresetSettings
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.domain.model.RecognizeSettings
import com.benyi.superpaste.domain.recognize.EntityRecognizer

/**
 * 记录的自动类型判定：
 * - 整行是一条手机号 → 手机号
 * - 整行是一个邮箱 → 邮箱
 * - 含任一识别实体（包括独占一行的网址、数字串、日期）→ 混合文本
 * - 其余 → 普通文本
 */
object RecordClassifier {

    fun classify(
        text: String,
        settings: RecognizeSettings = RecognizeSettings(),
        digitMinLength: Int = PresetSettings.DEFAULT_DIGIT_MIN_LENGTH,
    ): RecordType {
        val body = text.trim()
        if (body.isEmpty()) return RecordType.TEXT
        val entities = EntityRecognizer(settings, digitMinLength).recognize(body)
        if (entities.isEmpty()) return RecordType.TEXT
        val whole = entities.filter { it.start == 0 && it.end == body.length }
        if (whole.size == 1) {
            when (whole[0].type) {
                EntityType.PHONE -> return RecordType.PHONE
                EntityType.EMAIL -> return RecordType.EMAIL
                else -> Unit
            }
        }
        return RecordType.MIXED
    }
}

/** 重复记录的处理决定 */
object DuplicatePolicy {

    enum class Decision {
        /** 没有重复，直接记 */
        PROCEED,

        /** 去重开关开着，直接跳过 */
        SKIP,

        /** 去重开关关着，交给用户选 */
        ASK,
    }

    fun decide(existingCount: Int, dedupeEnabled: Boolean): Decision = when {
        existingCount <= 0 -> Decision.PROCEED
        dedupeEnabled -> Decision.SKIP
        else -> Decision.ASK
    }
}
