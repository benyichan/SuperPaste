package com.benyi.superpaste

import android.app.ComponentCaller
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.benyi.superpaste.platform.IntentInbox
import com.benyi.superpaste.ui.RootScreen
import com.benyi.superpaste.ui.theme.AppTheme
import com.benyi.superpaste.vm.RootViewModel

/**
 * 唯一的 Activity，singleTask。
 * 别的应用通过「分享」或「处理文本」送来的内容在这里接住，转交给清洗页。
 */
class MainActivity : ComponentActivity() {

    private val rootVm: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        rootVm.offerIncoming(IntentInbox.parse(intent))
        setContent {
            AppTheme {
                RootScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        rootVm.offerIncoming(IntentInbox.parse(intent))
    }

    /** Android 15 起系统改调这个签名。两个都覆写，各自处理一遍，不会重复 */
    override fun onNewIntent(intent: Intent, componentCaller: ComponentCaller) {
        setIntent(intent)
        rootVm.offerIncoming(IntentInbox.parse(intent))
    }
}
