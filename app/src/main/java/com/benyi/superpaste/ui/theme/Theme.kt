package com.benyi.superpaste.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.domain.settings.AppSettings
import com.benyi.superpaste.domain.settings.ThemeMode
import kotlinx.coroutines.flow.catch

/** 玻璃面用大圆角，内嵌面与按钮用中圆角，小件用小圆角 */
val AcrylicShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** 沿用系统字体（中文交给厂商默认黑体），只把几处字号与字重定下来 */
val AcrylicTypography = Typography()

@Composable
fun SuperPasteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val acrylic = if (darkTheme) DarkAcrylic else LightAcrylic
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = acrylic.accent,
            onPrimary = Color(0xFF0F1114),
            primaryContainer = acrylic.accentDeep.copy(alpha = 0.22f),
            onPrimaryContainer = acrylic.accentDeep,
            secondary = acrylic.inkSecondary,
            onSecondary = Color(0xFF0F1114),
            background = acrylic.canvasTop,
            onBackground = acrylic.ink,
            surface = Color(0xFF1C1F25),
            onSurface = acrylic.ink,
            surfaceVariant = Color(0xFF24282F),
            onSurfaceVariant = acrylic.inkSecondary,
            surfaceContainer = Color(0xFF20242A),
            surfaceContainerHigh = Color(0xFF262B32),
            surfaceContainerHighest = Color(0xFF2C3139),
            outline = acrylic.outline,
            outlineVariant = acrylic.outline,
            error = acrylic.danger,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = acrylic.accent,
            onPrimary = Color.White,
            primaryContainer = acrylic.accentDeep.copy(alpha = 0.14f),
            onPrimaryContainer = acrylic.accentDeep,
            secondary = acrylic.inkSecondary,
            onSecondary = Color.White,
            background = acrylic.canvasTop,
            onBackground = acrylic.ink,
            surface = Color.White,
            onSurface = acrylic.ink,
            surfaceVariant = Color(0xFFF1F2F4),
            onSurfaceVariant = acrylic.inkSecondary,
            surfaceContainer = Color(0xFFF7F8F9),
            surfaceContainerHigh = Color.White,
            surfaceContainerHighest = Color.White,
            outline = acrylic.outline,
            outlineVariant = acrylic.outline,
            error = acrylic.danger,
            onError = Color.White,
        )
    }
    CompositionLocalProvider(LocalAcrylicColors provides acrylic) {
        MaterialTheme(colorScheme = scheme, typography = AcrylicTypography, shapes = AcrylicShapes, content = content)
    }
}

/** 跟着设置里的主题模式走的应用主题：跟随系统 / 浅色 / 深色 */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val settings by AppGraph.settings.settings
        .catch { emit(AppSettings()) }
        .collectAsState(initial = AppSettings())
    val dark = when (settings.theme) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    SuperPasteTheme(darkTheme = dark, content = content)
}
