package com.benyi.superpaste.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.benyi.superpaste.ui.Tab
import com.benyi.superpaste.ui.theme.AcrylicColors
import com.benyi.superpaste.ui.theme.DarkAcrylic
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** 背景模糊的共享状态：画布是模糊源，玻璃面是模糊效果。由 [AcrylicRoot] 提供。 */
val LocalHazeState = staticCompositionLocalOf<HazeState> { error("需要先套 AcrylicRoot") }

/** 当前主题对应的模糊参数。由 [AcrylicRoot] 提供。 */
val LocalHazeStyle = staticCompositionLocalOf { HazeStyle.Unspecified }

/**
 * 亚克力画布 + 模糊源，整个应用的根布局，里面的玻璃卡片模糊的都是它。
 * 它必须先于所有 hazeEffect 绘制，所以排在内容前面。
 */
@Composable
fun AcrylicRoot(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val hazeState = rememberHazeState()
    val acrylic = LocalAcrylicColors.current
    val hazeStyle = HazeStyle(
        backgroundColor = acrylic.canvasTop,
        tints = listOf(HazeTint(acrylic.glassFill)),
        blurRadius = 24.dp,
        noiseFactor = if (acrylic === DarkAcrylic) 0.08f else 0.06f,
        // Android 11 及以下没有背景模糊，退化为更实的半透明面
        fallbackTint = HazeTint(acrylic.glassFillStrong),
    )
    CompositionLocalProvider(LocalHazeState provides hazeState, LocalHazeStyle provides hazeStyle) {
        Box(modifier.fillMaxSize()) {
            AcrylicCanvas(Modifier.fillMaxSize().hazeSource(hazeState))
            content()
        }
    }
}

/** 冷灰渐变画布，叠三团色雾。根布局与全屏覆盖页都用它 */
@Composable
fun AcrylicCanvas(modifier: Modifier = Modifier) {
    val c = LocalAcrylicColors.current
    Box(modifier.background(Brush.verticalGradient(listOf(c.canvasTop, c.canvasBottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            mist(Offset(size.width * 0.12f, size.height * 0.10f), size.width * 0.58f, c.mistBlue)
            mist(Offset(size.width * 0.94f, size.height * 0.40f), size.width * 0.62f, c.mistPurple)
            mist(Offset(size.width * 0.16f, size.height * 0.94f), size.width * 0.66f, c.mistMint)
        }
    }
}

private fun DrawScope.mist(center: Offset, radius: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.55f), color.copy(alpha = 0f)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/**
 * 玻璃卡片：大圆角、背景模糊、顶部一道白色高光、柔和弥散阴影。
 *
 * @param blur 关掉就只是半透明面。同屏模糊层数有预算，小控件别开
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    elevation: Dp = 14.dp,
    blur: Boolean = true,
    highlight: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    // 卡片内容按纵向排列；要自由布局的调用方自己在外面包一层
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalAcrylicColors.current
    val haze = LocalHazeState.current
    val style = LocalHazeStyle.current
    Box(
        modifier
            .shadow(elevation, shape, clip = false, ambientColor = c.shadow, spotColor = c.shadow)
            .clip(shape)
            .then(if (blur) Modifier.hazeEffect(haze, style) else Modifier.background(c.glassFill))
            .border(1.dp, c.glassBorder, shape)
            .drawBehind {
                if (highlight) {
                    val start = size.width * 0.06f
                    val end = size.width * 0.94f
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(c.glassHighlight.copy(alpha = 0f), c.glassHighlight, c.glassHighlight.copy(alpha = 0f)),
                            startX = start,
                            endX = end,
                        ),
                        start = Offset(start, 1.dp.toPx()),
                        end = Offset(end, 1.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }
            }
            .padding(contentPadding),
    ) {
        Column(content = content)
    }
}

/** 玻璃上的内嵌面：输入区、摘要区、只读文本区这类再深一层的地方 */
@Composable
fun InsetSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    contentPadding: Dp = 14.dp,
    content: @Composable () -> Unit,
) {
    val c = LocalAcrylicColors.current
    Box(
        modifier
            .clip(shape)
            .background(c.insetFill)
            .border(1.dp, c.outline, shape)
            .padding(contentPadding),
    ) {
        content()
    }
}

@Composable
private fun rememberPressScale(source: MutableInteractionSource): Float {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "pressScale")
    return scale
}

/**
 * 玻璃胶囊按钮，所有按钮同一个样式。
 * 同排使用时给每个按钮 weight(1f)、行内 spacedBy(12.dp)，就是等宽等距的一排。
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 44.dp,
    tint: Color? = null,
) {
    val c = LocalAcrylicColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    val shape = RoundedCornerShape(height / 2)
    val foreground = tint ?: c.ink
    Row(
        modifier
            .height(height)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(6.dp, shape, clip = false, ambientColor = c.shadow, spotColor = c.shadow)
            .clip(shape)
            .background(c.buttonFill)
            .border(1.dp, c.glassBorder, shape)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = foreground)
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (enabled) foreground else c.inkTertiary,
            maxLines = 1,
        )
    }
}

/** 小按钮的半透明填充：浅色是白，深色是淡白 */
val AcrylicColors.buttonFill: Color
    get() = if (this === DarkAcrylic) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.58f)

/** 圆形玻璃图标键，用在标题栏与行尾 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconTint: Color = LocalAcrylicColors.current.ink,
    enabled: Boolean = true,
) {
    val c = LocalAcrylicColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(c.buttonFill)
            .border(1.dp, c.glassBorder, CircleShape)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(size * 0.5f),
            tint = if (enabled) iconTint else c.inkTertiary,
        )
    }
}

/**
 * 标题栏：透明底，标题在左，右侧一排圆形图标键。
 * 内容会从它下面滚过去，页面自己留出 statusBars + 60dp 的顶部空间。
 */
@Composable
fun AcrylicTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalAcrylicColors.current
    Row(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(60.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = c.ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** 悬浮玻璃底栏，选中项托在抬起的白色胶囊上 */
@Composable
fun AcrylicNavBar(
    current: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    badge: (Tab) -> Int = { 0 },
) {
    val c = LocalAcrylicColors.current
    val haze = LocalHazeState.current
    val style = LocalHazeStyle.current
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
            .height(68.dp)
            .shadow(20.dp, shape, clip = false, ambientColor = c.shadow, spotColor = c.shadow)
            .clip(shape)
            .hazeEffect(haze, style) {
                tints = listOf(HazeTint(c.navBarFill))
                fallbackTint = HazeTint(c.glassFillStrong)
            }
            .border(1.dp, c.glassBorder, shape)
            .padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Tab.entries.forEach { tab ->
            NavItem(
                tab = tab,
                selected = tab == current,
                badge = badge(tab),
                onClick = { onSelect(tab) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NavItem(
    tab: Tab,
    selected: Boolean,
    badge: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalAcrylicColors.current
    val interaction = remember { MutableInteractionSource() }
    val lift by animateDpAsState(if (selected) 9.dp else 0.dp, label = "navLift")
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .fillMaxSize()
            .shadow(lift, shape, clip = false, ambientColor = c.shadow, spotColor = c.shadow)
            .clip(shape)
            .background(if (selected) c.navSelectedFill else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(
                imageVector = if (selected) tab.filledIcon else tab.outlinedIcon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = if (selected) c.ink else c.inkTertiary,
            )
            if (badge > 0) {
                Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-5).dp))
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            tab.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) c.ink else c.inkTertiary,
            maxLines = 1,
        )
    }
}

@Composable
private fun Badge(count: Int, modifier: Modifier = Modifier) {
    val label = if (count > 99) "99+" else count.toString()
    Box(
        modifier
            .height(16.dp)
            .width(if (label.length > 1) 26.dp else 16.dp)
            .clip(CircleShape)
            .background(Color(0xFFE5484D)),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, fontSize = 10.sp, maxLines = 1)
    }
}
