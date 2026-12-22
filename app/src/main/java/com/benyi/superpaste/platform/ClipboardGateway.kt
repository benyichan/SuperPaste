package com.benyi.superpaste.platform

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context

/** 读剪切板的三种结果，提示语按这个区分 */
sealed interface ClipboardRead {
    data class Text(val value: String) : ClipboardRead
    data object Empty : ClipboardRead

    /** 系统或厂商 ROM 没允许读 */
    data object Denied : ClipboardRead
}

/**
 * 剪切板读写。只有用户点「剪切板」或开了自动读取开关时才会读，不做任何监听。
 */
class ClipboardGateway(context: Context) {

    private val appContext = context.applicationContext
    private val manager: ClipboardManager?
        get() = appContext.getSystemService(ClipboardManager::class.java)

    fun read(): ClipboardRead {
        val cm = manager ?: return ClipboardRead.Denied
        return try {
            val clip = cm.primaryClip ?: return ClipboardRead.Empty
            val description = clip.description
            val isText = description == null ||
                description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
                description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
            if (!isText) return ClipboardRead.Empty
            val text = clip.getItemAt(0)?.coerceToText(appContext)?.toString()
            if (text.isNullOrEmpty()) ClipboardRead.Empty else ClipboardRead.Text(text)
        } catch (e: Exception) {
            ClipboardRead.Denied
        }
    }

    /** 返回 false 表示系统拒绝了写入 */
    fun copy(text: String): Boolean {
        val cm = manager ?: return false
        return try {
            cm.setPrimaryClip(ClipData.newPlainText("SuperPaste", text))
            true
        } catch (e: Exception) {
            false
        }
    }
}
