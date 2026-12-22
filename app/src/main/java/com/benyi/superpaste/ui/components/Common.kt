package com.benyi.superpaste.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

fun formatTime(millis: Long): String =
    timeFormatter.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun formatSize(chars: Int): String =
    if (chars >= 10_000) String.format(java.util.Locale.US, "%.1f 万字", chars / 10_000.0) else "$chars 字"

/** 标题 + 可选说明 + 开关，一行 */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val c = LocalAcrylicColors.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onCheckedChange(!checked)
            }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) c.ink else c.inkTertiary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** 分区小标题，右侧可以放操作 */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = LocalAcrylicColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = c.ink,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
    }
}

/** 空状态提示 */
@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val c = LocalAcrylicColors.current
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = c.inkTertiary, modifier = Modifier.size(36.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.inkTertiary, textAlign = TextAlign.Center)
    }
}

/**
 * 图标在上、小字在下的工具按钮。同排用 weight(1f) + spacedBy(12.dp) 就是等宽等距的一排。
 */
@Composable
fun ToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 58.dp,
) {
    val c = LocalAcrylicColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .height(height)
            .clip(shape)
            .background(c.buttonFill)
            .border(1.dp, c.glassBorder, shape)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = if (enabled) c.ink else c.inkTertiary)
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) c.ink else c.inkTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 亚克力风格的对话框，按钮由调用方给，同排两个按钮各占 weight(1f) */
@Composable
fun AcrylicDialog(
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    title: String? = null,
    text: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = LocalAcrylicColors.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                blur = false,
                elevation = 22.dp,
                contentPadding = PaddingValues(24.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (title != null) {
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = c.ink)
                    }
                    if (text != null) {
                        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.inkSecondary)
                    }
                    if (content != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions,
                    )
                }
            }
        }
    }
}

/**
 * 确认对话框，两个按钮等宽。
 * @param twoStep 打开后确认键要连点两次：第一下变成「再点一次确认」，3 秒内不点就复原。永久删除用它
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    twoStep: Boolean = false,
) {
    val c = LocalAcrylicColors.current
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(twoStep, armed) {
        if (twoStep && armed) {
            delay(3000)
            armed = false
        }
    }
    val dangerTint = if (danger) c.danger else null
    AcrylicDialog(onDismiss = onDismiss, title = title, text = message, actions = {
        GlassButton("取消", onClick = onDismiss, modifier = Modifier.weight(1f))
        GlassButton(
            text = if (armed) "再点一次确认" else confirmText,
            onClick = {
                if (twoStep && !armed) armed = true else onConfirm()
            },
            modifier = Modifier.weight(1f),
            tint = dangerTint,
        )
    })
}

/** 表单输入框：透明底、圆角，错误时描边与说明变红 */
@Composable
fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    supportingText: String? = null,
    isError: Boolean = false,
    onSearch: (() -> Unit)? = null,
    password: Boolean = false,
) {
    val c = LocalAcrylicColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.testTag("field_$label"),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else maxLines,
        isError = isError,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else keyboardType,
            imeAction = if (onSearch != null) ImeAction.Search else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        shape = RoundedCornerShape(16.dp),
        supportingText = supportingText?.let { text ->
            { Text(text, color = if (isError) c.danger else c.inkSecondary) }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = c.ink,
            unfocusedTextColor = c.ink,
            focusedBorderColor = c.accentDeep,
            unfocusedBorderColor = c.outline,
            errorBorderColor = c.danger,
            focusedLabelColor = c.accentDeep,
            unfocusedLabelColor = c.inkSecondary,
            errorLabelColor = c.danger,
            cursorColor = c.accentDeep,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
            focusedPlaceholderColor = c.inkTertiary,
            unfocusedPlaceholderColor = c.inkTertiary,
        ),
    )
}

/** 记录类型的彩色小标签 */
@Composable
fun RecordTypeBadge(type: RecordType, modifier: Modifier = Modifier) {
    val c = LocalAcrylicColors.current
    val (bg, fg) = when (type) {
        RecordType.PHONE -> c.phoneBg to c.phoneFg
        RecordType.EMAIL -> c.emailBg to c.emailFg
        RecordType.MIXED -> c.urlBg to c.urlFg
        RecordType.TEXT -> c.insetFillHover to c.inkSecondary
    }
    Text(
        type.label,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** 可点选的筛选片，选中后变成墨色实心 */
@Composable
fun FilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalAcrylicColors.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) c.ink else c.insetFill)
            .border(1.dp, if (selected) Color.Transparent else c.outline, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .height(32.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) c.toastInk else c.inkSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
