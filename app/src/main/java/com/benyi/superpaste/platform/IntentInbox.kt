package com.benyi.superpaste.platform

import android.content.Intent

/**
 * 从别的应用接进来的文本：系统分享菜单（ACTION_SEND）与「处理文本」（ACTION_PROCESS_TEXT）。
 */
object IntentInbox {

    enum class Via { SEND, PROCESS_TEXT }

    data class Incoming(val text: String, val via: Via)

    /** 解析入口 Intent；不是文本入口或内容为空时返回 null */
    fun parse(intent: Intent?): Incoming? {
        if (intent == null) return null
        return try {
            when (intent.action) {
                Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { Incoming(it, Via.SEND) }

                Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { Incoming(it, Via.PROCESS_TEXT) }

                else -> null
            }
        } catch (e: Exception) {
            // 别的应用塞了畸形数据，当作没有
            null
        }
    }
}
