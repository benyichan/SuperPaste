package com.benyi.superpaste.ui.clean

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.benyi.superpaste.domain.pipeline.TrialDiff
import com.benyi.superpaste.ui.components.AcrylicTopBar
import com.benyi.superpaste.ui.components.GlassButton
import com.benyi.superpaste.ui.components.GlassCard
import com.benyi.superpaste.ui.components.Highlight
import com.benyi.superpaste.ui.theme.LocalAcrylicColors
import com.benyi.superpaste.vm.CleanViewModel

/** 试运行对比页：逐行标出未变 / 新增 / 删除 / 修改，最后选采用还是放弃 */
@Composable
fun TrialDiffScreen(vm: CleanViewModel, onClose: () -> Unit) {
    val trial = vm.trial
    if (trial == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val c = LocalAcrylicColors.current
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().testTag("trial_screen")) {
        AcrylicTopBar(title = "试运行对比", onBack = onClose)
        val added = trial.rows.count { it.kind == TrialDiff.Kind.ADDED }
        val removed = trial.rows.count { it.kind == TrialDiff.Kind.REMOVED }
        val changed = trial.rows.count { it.kind == TrialDiff.Kind.CHANGED }
        val same = trial.rows.count { it.kind == TrialDiff.Kind.SAME }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("trial_list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "stats") {
                GlassCard(contentPadding = PaddingValues(18.dp)) {
                    Text(
                        "试运行不会改动当前结果",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = c.ink,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "共 ${trial.rows.size} 行：新增 $added · 删除 $removed · 修改 $changed · 未变 $same",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkSecondary,
                    )
                }
            }
            itemsIndexed(trial.rows, key = { index, _ -> index }) { index, row ->
                DiffRow(row, index)
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassButton("放弃", onClick = {
                vm.discardTrial()
                onClose()
            }, modifier = Modifier.weight(1f).testTag("trial_discard"))
            GlassButton("采用", onClick = {
                vm.adoptTrial()
                onClose()
            }, modifier = Modifier.weight(1f).testTag("trial_adopt"))
        }
    }
}

@Composable
private fun DiffRow(row: TrialDiff.Row, index: Int) {
    val c = LocalAcrylicColors.current
    val (bar, label) = when (row.kind) {
        TrialDiff.Kind.SAME -> c.inkTertiary to row.kind.label
        TrialDiff.Kind.ADDED -> c.success to row.kind.label
        TrialDiff.Kind.REMOVED -> c.danger to row.kind.label
        TrialDiff.Kind.CHANGED -> c.accentDeep to row.kind.label
    }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(bar),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = bar, fontWeight = FontWeight.Medium)
            when (row.kind) {
                TrialDiff.Kind.REMOVED -> Text(
                    Highlight.struck(row.old.orEmpty(), c.inkSecondary),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("trial_row_$index"),
                )

                TrialDiff.Kind.CHANGED -> {
                    Text(
                        Highlight.struck(row.old.orEmpty(), c.inkSecondary),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("trial_row_$index"),
                    )
                    Text(row.new.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                }

                else -> Text(
                    row.new.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (row.kind == TrialDiff.Kind.SAME) c.inkSecondary else c.ink,
                    modifier = Modifier.testTag("trial_row_$index"),
                )
            }
        }
    }
}
