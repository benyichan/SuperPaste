package com.benyi.superpaste

import android.app.Application
import com.benyi.superpaste.data.AppGraph

/**
 * 应用入口。在这里初始化依赖图：打开数据库（含启动自检）、准备各仓库。
 */
class SuperPasteApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
    }
}
