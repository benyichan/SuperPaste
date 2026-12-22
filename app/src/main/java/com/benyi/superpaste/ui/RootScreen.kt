package com.benyi.superpaste.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benyi.superpaste.data.AppGraph
import com.benyi.superpaste.domain.model.ResultLine
import com.benyi.superpaste.platform.IntentInbox
import com.benyi.superpaste.ui.clean.CleanHistoryScreen
import com.benyi.superpaste.ui.clean.CleanScreen
import com.benyi.superpaste.ui.clean.TrialDiffScreen
import com.benyi.superpaste.ui.components.AcrylicCanvas
import com.benyi.superpaste.ui.components.AcrylicNavBar
import com.benyi.superpaste.ui.components.AcrylicRoot
import com.benyi.superpaste.ui.components.AcrylicSnackbarHost
import com.benyi.superpaste.ui.components.Toasts
import com.benyi.superpaste.ui.records.RecordDetailScreen
import com.benyi.superpaste.ui.records.RecordsScreen
import com.benyi.superpaste.ui.records.RecycleScreen
import com.benyi.superpaste.ui.records.SearchScreen
import com.benyi.superpaste.ui.records.TagPickerScreen
import com.benyi.superpaste.ui.records.TagsScreen
import com.benyi.superpaste.ui.rules.RuleEditScreen
import com.benyi.superpaste.ui.rules.RulesScreen
import com.benyi.superpaste.ui.settings.SettingsScreen
import com.benyi.superpaste.vm.CleanViewModel
import com.benyi.superpaste.vm.Overlay
import com.benyi.superpaste.vm.RootViewModel

/**
 * 应用根布局：亚克力画布 + 四个主页面 + 悬浮底栏 + 全屏覆盖页 + 统一提示条。
 */
@Composable
fun RootScreen() {
    val rootVm: RootViewModel = viewModel()
    val cleanVm: CleanViewModel = viewModel()
    val tab by rootVm.tab.collectAsState()
    val incoming by rootVm.incoming.collectAsState()
    val cleanState by cleanVm.state.collectAsState()
    val trashCount by AppGraph.records.trashCount.collectAsState(initial = 0)
    val snackbarHost = remember { SnackbarHostState() }
    val context = LocalContext.current
    val overlays = rootVm.overlays

    // 别的应用分享进来、或系统「处理文本」送进来的内容
    LaunchedEffect(incoming) {
        val item = incoming ?: return@LaunchedEffect
        cleanVm.importExternal(item.text)
        rootVm.consumeIncoming()
        Toasts.success(if (item.via == IntentInbox.Via.PROCESS_TEXT) "已接收选中的文本" else "已接收分享的文本")
    }

    // 回到前台时看要不要自动读取剪切板（开关默认关）
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) cleanVm.onResumed(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = overlays.isNotEmpty()) { rootVm.pop() }

    AcrylicRoot {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { AcrylicSnackbarHost(snackbarHost) },
            bottomBar = {
                AcrylicNavBar(
                    current = tab,
                    onSelect = rootVm::switchTab,
                    badge = { if (it == Tab.RECORDS) trashCount else 0 },
                )
            },
        ) { padding ->
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "tab",
                modifier = Modifier.fillMaxSize().testTag("tab_content"),
            ) { current ->
                when (current) {
                    Tab.CLEAN -> CleanScreen(
                        bottomPadding = padding,
                        onOpenSearch = { rootVm.push(Overlay.Search) },
                        onOpenTrial = { rootVm.push(Overlay.TrialDiff) },
                        onOpenHistory = { rootVm.push(Overlay.CleanHistory) },
                    )

                    Tab.RECORDS -> RecordsScreen(bottomPadding = padding, rootVm = rootVm)
                    Tab.RULES -> RulesScreen(bottomPadding = padding, rootVm = rootVm)
                    Tab.SETTINGS -> SettingsScreen(bottomPadding = padding, onOpenRules = { rootVm.switchTab(Tab.RULES) })
                }
            }
        }

        // 全屏覆盖页：只画栈顶那一个，滑入淡入
        AnimatedContent(
            targetState = overlays.lastOrNull(),
            transitionSpec = {
                (fadeIn(tween(200)) + slideInHorizontally(tween(260)) { it / 6 }) togetherWith fadeOut(tween(160))
            },
            label = "overlay",
            modifier = Modifier.fillMaxSize(),
        ) { overlay ->
            if (overlay != null) {
                // 整屏吃掉点击，下面的主页收不到；覆盖页带自己的画布，不透出主页内容
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .testTag("overlay_root"),
                ) {
                    AcrylicCanvas(Modifier.matchParentSize())
                    Box(Modifier.matchParentSize()) {
                        OverlayHost(overlay = overlay, rootVm = rootVm, cleanVm = cleanVm, resultLines = cleanState.resultLines)
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayHost(
    overlay: Overlay,
    rootVm: RootViewModel,
    cleanVm: CleanViewModel,
    resultLines: List<ResultLine>,
) {
    when (overlay) {
        Overlay.Search -> SearchScreen(
            resultLines = resultLines,
            onClose = rootVm::pop,
            onOpenRecord = { rootVm.push(Overlay.RecordDetail(it)) },
        )

        Overlay.RecycleBin -> RecycleScreen(
            onClose = rootVm::pop,
            onOpenRecord = { rootVm.push(Overlay.RecordDetail(it)) },
        )

        Overlay.Tags -> TagsScreen(onClose = rootVm::pop)

        Overlay.TrialDiff -> TrialDiffScreen(vm = cleanVm, onClose = rootVm::pop)

        Overlay.CleanHistory -> CleanHistoryScreen(onClose = rootVm::pop)

        is Overlay.RuleEdit -> RuleEditScreen(ruleId = overlay.ruleId, onClose = rootVm::pop)

        is Overlay.RecordDetail -> RecordDetailScreen(
            recordId = overlay.id,
            onClose = rootVm::pop,
            onPickTags = { rootVm.push(Overlay.TagPicker(listOf(overlay.id))) },
        )

        is Overlay.TagPicker -> TagPickerScreen(recordIds = overlay.recordIds, onClose = rootVm::pop)
    }
}
