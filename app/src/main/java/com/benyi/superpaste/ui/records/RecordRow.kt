package com.benyi.superpaste.ui.records

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.benyi.superpaste.data.repository.RecordRepository
import com.benyi.superpaste.domain.model.RecordType
import com.benyi.superpaste.ui.components.RecordTypeBadge
import com.benyi.superpaste.ui.theme.LocalAcrylicColors

/**
 * 记录列表里的一行：内容、类型、标签、时间。列表、回收站、搜索结果共用。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecordRowView(
    row: RecordRepository.Row,
    tagNames: Map<String, String>,
    timeLabel: String,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    content: AnnotatedString? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalAcrylicColors.current
    val shape = RoundedCornerShape(16.dp)
    val type = RecordType.fromCode(row.record.type) ?: RecordType.TEXT
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) c.selectionFill else c.rowFill)
            .then(if (selected) Modifier.border(1.dp, c.accentDeep.copy(alpha = 0.45f), shape) else Modifier)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongPress,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("record_row_${row.record.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "已选中" else "未选中",
                tint = if (selected) c.accentDeep else c.inkTertiary,
                modifier = Modifier.padding(end = 10.dp).size(20.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                content ?: AnnotatedString(row.record.content),
                style = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.size(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecordTypeBadge(type)
                row.tagIds.take(3).forEach { tagId ->
                    val name = tagNames[tagId] ?: return@forEach
                    Text(
                        "#$name",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accentDeep,
                        maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.accentSoft).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (row.tagIds.size > 3) {
                    Text("+${row.tagIds.size - 3}", style = MaterialTheme.typography.labelSmall, color = c.inkTertiary)
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        trailing?.invoke()
        Text(timeLabel, style = MaterialTheme.typography.labelSmall, color = c.inkTertiary, modifier = Modifier.padding(start = 8.dp))
    }
}
