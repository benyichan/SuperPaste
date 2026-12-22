package com.benyi.superpaste.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector

/** 底部四个主页面。描边图标是未选中，实心图标是选中 */
enum class Tab(
    val label: String,
    val outlinedIcon: ImageVector,
    val filledIcon: ImageVector,
) {
    CLEAN("清洗", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome),
    RECORDS("记录", Icons.Outlined.Bookmarks, Icons.Filled.Bookmarks),
    RULES("规则", Icons.Outlined.Tune, Icons.Filled.Tune),
    SETTINGS("设置", Icons.Outlined.Settings, Icons.Filled.Settings),
}
