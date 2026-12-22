package com.benyi.superpaste.platform

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.benyi.superpaste.ui.components.Toasts

/** 把文本交给系统分享面板 */
object ShareGateway {

    fun share(context: Context, text: String, title: String = "分享文本") {
        if (text.isBlank()) {
            Toasts.error("没有可分享的内容")
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            Toasts.error("暂时无法打开分享面板")
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            activity.startActivity(Intent.createChooser(intent, title))
        } catch (e: ActivityNotFoundException) {
            Toasts.error("没有能接收文本的分享应用")
        }
    }

    /** Compose 里拿到的是 ContextWrapper，一层层剥到 Activity */
    private fun Context.findActivity(): Activity? {
        var current = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
