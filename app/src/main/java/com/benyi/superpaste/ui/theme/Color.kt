package com.benyi.superpaste.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.benyi.superpaste.domain.model.EntityType

/**
 * 亚克力调色板。浅色、深色各一份，组件只读 [LocalAcrylicColors]。
 *
 * 实体高亮五色约定：手机号雾蓝、邮箱薄荷、网址浅紫、数字串琥珀、日期玫瑰。
 */
@Immutable
data class AcrylicColors(
    /** 画布上下两端的冷灰 */
    val canvasTop: Color,
    val canvasBottom: Color,
    /** 画布上的三团色雾，给毛玻璃提供可透出的颜色 */
    val mistBlue: Color,
    val mistPurple: Color,
    val mistMint: Color,
    /** 玻璃面的着色（自带透明度） */
    val glassFill: Color,
    /** 系统不支持背景模糊时（Android 11 及以下）用的更实的面 */
    val glassFillStrong: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    /** 玻璃面上的内嵌面：输入区、摘要区 */
    val insetFill: Color,
    val insetFillHover: Color,
    /** 画布上直接摆放的行（结果行、记录行）的半透明底 */
    val rowFill: Color,
    /** 墨色：主文字、选中态 */
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    /** 强调色雾蓝：开关、进度、勾选 */
    val accent: Color,
    /** 雾蓝的深色版，用在需要读得清的文字上 */
    val accentDeep: Color,
    val accentSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val success: Color,
    val shadow: Color,
    /** 底部导航条与其中选中胶囊 */
    val navBarFill: Color,
    val navSelectedFill: Color,
    val phoneBg: Color,
    val phoneFg: Color,
    val emailBg: Color,
    val emailFg: Color,
    val urlBg: Color,
    val urlFg: Color,
    val digitsBg: Color,
    val digitsFg: Color,
    val dateBg: Color,
    val dateFg: Color,
    /** 弹层后面的遮罩 */
    val scrim: Color,
    /** 输入框一类的细描边 */
    val outline: Color,
    /** 行被选中时的底色 */
    val selectionFill: Color,
    /** Snackbar 底色与文字 */
    val toastFill: Color,
    val toastInk: Color,
)

private fun white(alpha: Float) = Color.White.copy(alpha = alpha)
private fun black(alpha: Float) = Color.Black.copy(alpha = alpha)

val LightAcrylic = AcrylicColors(
    canvasTop = Color(0xFFEEF0F3),
    canvasBottom = Color(0xFFE3E6EB),
    mistBlue = Color(0xFFB9D7EE),
    mistPurple = Color(0xFFD5D1F0),
    mistMint = Color(0xFFC9E9DD),
    glassFill = white(0.62f),
    glassFillStrong = white(0.88f),
    glassBorder = white(0.72f),
    glassHighlight = white(0.95f),
    insetFill = black(0.035f),
    insetFillHover = black(0.06f),
    rowFill = white(0.40f),
    ink = Color(0xFF17181A),
    inkSecondary = Color(0xFF5B6068),
    inkTertiary = Color(0xFF8A9099),
    accent = Color(0xFF8EC4E2),
    accentDeep = Color(0xFF2F7FB3),
    accentSoft = Color(0xFF8EC4E2).copy(alpha = 0.28f),
    danger = Color(0xFFE5484D),
    dangerSoft = Color(0xFFE5484D).copy(alpha = 0.14f),
    success = Color(0xFF2E8B62),
    shadow = black(0.10f),
    navBarFill = white(0.35f),
    navSelectedFill = white(0.94f),
    phoneBg = Color(0xFF8EC4E2).copy(alpha = 0.30f),
    phoneFg = Color(0xFF245F87),
    emailBg = Color(0xFF5CC6A4).copy(alpha = 0.26f),
    emailFg = Color(0xFF1A6F52),
    urlBg = Color(0xFFB59CE8).copy(alpha = 0.26f),
    urlFg = Color(0xFF5B3DA3),
    digitsBg = Color(0xFFF3B95A).copy(alpha = 0.32f),
    digitsFg = Color(0xFF7E520A),
    dateBg = Color(0xFFF08CA5).copy(alpha = 0.26f),
    dateFg = Color(0xFF98304F),
    scrim = black(0.32f),
    outline = black(0.08f),
    selectionFill = Color(0xFF8EC4E2).copy(alpha = 0.20f),
    toastFill = Color(0xFF26282C),
    toastInk = Color(0xFFF3F4F6),
)

val DarkAcrylic = AcrylicColors(
    canvasTop = Color(0xFF0F1114),
    canvasBottom = Color(0xFF171A20),
    mistBlue = Color(0xFF27405A),
    mistPurple = Color(0xFF38305A),
    mistMint = Color(0xFF23423F),
    glassFill = white(0.10f),
    glassFillStrong = white(0.17f),
    glassBorder = white(0.14f),
    glassHighlight = white(0.26f),
    insetFill = white(0.06f),
    insetFillHover = white(0.10f),
    rowFill = white(0.07f),
    ink = Color(0xFFECEEF1),
    inkSecondary = Color(0xFFA6ACB6),
    inkTertiary = Color(0xFF767D88),
    accent = Color(0xFF8EC4E2),
    accentDeep = Color(0xFFA6D3EC),
    accentSoft = Color(0xFF8EC4E2).copy(alpha = 0.30f),
    danger = Color(0xFFFF6B70),
    dangerSoft = Color(0xFFFF6B70).copy(alpha = 0.18f),
    success = Color(0xFF5FC79A),
    shadow = black(0.40f),
    navBarFill = white(0.08f),
    navSelectedFill = white(0.20f),
    phoneBg = Color(0xFF8EC4E2).copy(alpha = 0.26f),
    phoneFg = Color(0xFFAEDAF3),
    emailBg = Color(0xFF5CC6A4).copy(alpha = 0.24f),
    emailFg = Color(0xFF8FE0C3),
    urlBg = Color(0xFFB59CE8).copy(alpha = 0.24f),
    urlFg = Color(0xFFCCB6F3),
    digitsBg = Color(0xFFF3B95A).copy(alpha = 0.26f),
    digitsFg = Color(0xFFF6CF8C),
    dateBg = Color(0xFFF08CA5).copy(alpha = 0.24f),
    dateFg = Color(0xFFF7AEC0),
    scrim = black(0.55f),
    outline = white(0.12f),
    selectionFill = Color(0xFF8EC4E2).copy(alpha = 0.22f),
    toastFill = Color(0xFFE9EBEE),
    toastInk = Color(0xFF17181A),
)

val LocalAcrylicColors = staticCompositionLocalOf { LightAcrylic }

/** 取某种实体类型的高亮配色：first 是底色，second 是字色 */
fun AcrylicColors.entityColors(type: EntityType): Pair<Color, Color> = when (type) {
    EntityType.PHONE -> phoneBg to phoneFg
    EntityType.EMAIL -> emailBg to emailFg
    EntityType.URL -> urlBg to urlFg
    EntityType.DIGITS -> digitsBg to digitsFg
    EntityType.DATE -> dateBg to dateFg
}
