package com.benyi.superpaste.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.benyi.superpaste.domain.model.Entity
import com.benyi.superpaste.domain.search.SearchMatcher
import com.benyi.superpaste.ui.theme.AcrylicColors
import com.benyi.superpaste.ui.theme.entityColors

/** 结果区、记录列表里带底色的文本都从这里生成 */
object Highlight {

    /** 实体按类型上色：手机号雾蓝、邮箱薄荷、网址浅紫、数字串琥珀、日期玫瑰 */
    fun entities(text: String, entities: List<Entity>, colors: AcrylicColors): AnnotatedString = buildAnnotatedString {
        append(text)
        for (e in entities) {
            val start = e.start.coerceIn(0, text.length)
            val end = e.end.coerceIn(0, text.length)
            if (end <= start) continue
            val (bg, fg) = colors.entityColors(e.type)
            addStyle(SpanStyle(background = bg, color = fg, fontWeight = FontWeight.Medium), start, end)
        }
    }

    /** 搜索词高亮：原文里直接包含的部分加粗着色，其余命中的（压缩形式匹配）不动 */
    fun search(text: String, query: String, color: Color): AnnotatedString {
        val ranges = SearchMatcher.highlightRanges(text, query)
        if (ranges.isEmpty()) return AnnotatedString(text)
        return buildAnnotatedString {
            append(text)
            for (r in ranges) {
                addStyle(SpanStyle(background = color, fontWeight = FontWeight.SemiBold), r.first, (r.last + 1).coerceAtMost(text.length))
            }
        }
    }

    /** 试运行对比里被去掉的旧文本 */
    fun struck(text: String, color: Color): AnnotatedString = buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(color = color, textDecoration = TextDecoration.LineThrough), 0, text.length)
    }
}
