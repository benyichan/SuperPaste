package com.benyi.superpaste.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * 全应用统一的操作反馈。
 * 页面和 ViewModel 都往这里发一句话，由 [AcrylicSnackbarHost] 显示成底部浮出的提示条；
 * 新提示来了就替换掉当前这条。
 */
object Toasts {
    enum class Kind { SUCCESS, INFO, ERROR }

    data class Message(val text: String, val kind: Kind)

    private val _events = MutableSharedFlow<Message>(extraBufferCapacity = 32)
    val events: SharedFlow<Message> = _events

    fun success(text: String) {
        _events.tryEmit(Message(text, Kind.SUCCESS))
    }

    /** 不算成功也不算失败的说明，比如「剪切板里没有文本」 */
    fun info(text: String) {
        _events.tryEmit(Message(text, Kind.INFO))
    }

    fun error(text: String) {
        _events.tryEmit(Message(text, Kind.ERROR))
    }
}

/** 底部提示条的宿主，放在 Scaffold 的 snackbarHost 里 */
@Composable
fun AcrylicSnackbarHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    var kind by remember { mutableStateOf(Toasts.Kind.INFO) }
    LaunchedEffect(host) {
        Toasts.events.collectLatest { message ->
            kind = message.kind
            host.currentSnackbarData?.dismiss()
            host.showSnackbar(
                message.text,
                duration = if (message.kind == Toasts.Kind.ERROR) SnackbarDuration.Long else SnackbarDuration.Short,
                withDismissAction = true,
            )
        }
    }
    SnackbarHost(host, modifier) { data -> AcrylicSnackbar(data, kind = kind) }
}

@Composable
private fun AcrylicSnackbar(data: SnackbarData, kind: Toasts.Kind) {
    val c = LocalAcrylicColors.current
    val shape = RoundedCornerShape(18.dp)
    val (icon, tint) = when (kind) {
        Toasts.Kind.ERROR -> Icons.Outlined.ErrorOutline to c.danger
        Toasts.Kind.SUCCESS -> Icons.Outlined.CheckCircle to c.success
        Toasts.Kind.INFO -> Icons.Outlined.Info to c.accentDeep
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .shadow(14.dp, shape, clip = false, ambientColor = c.shadow, spotColor = c.shadow)
            .clip(shape)
            .background(c.toastFill)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            icon,
            contentDescription = when (kind) {
                Toasts.Kind.ERROR -> "失败"
                Toasts.Kind.SUCCESS -> "成功"
                Toasts.Kind.INFO -> "提示"
            },
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            data.visuals.message,
            style = MaterialTheme.typography.bodyMedium,
            color = c.toastInk,
            maxLines = 3,
        )
    }
}
