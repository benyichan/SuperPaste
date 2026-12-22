package com.benyi.superpaste.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 隐私护栏：Manifest 里不允许出现任何权限声明（尤其 INTERNET），备份必须关闭。
 * 这条测试失败说明有人加了权限，交付前的 aapt 复核是第二道防线。
 */
class PrivacyGuardTest {

    private fun manifest(): File {
        // Gradle 跑单元测试时工作目录是模块目录 app/
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到 AndroidManifest.xml，当前目录：${File(".").absolutePath}")
    }

    @Test
    fun 不声明任何权限() {
        // 先剥掉 XML 注释再断言：注释里的举例文字（比如「没有 INTERNET」）不算声明；(?s) 让点号跨行
        val text = manifest().readText(Charsets.UTF_8).replace(Regex("(?s)<!--.*?-->"), "")
        assertFalse("Manifest 不应包含 uses-permission", text.contains("uses-permission"))
        assertFalse("Manifest 不应包含 INTERNET", text.contains("INTERNET"))
    }

    @Test
    fun 系统备份关闭并配了排除规则() {
        val text = manifest().readText(Charsets.UTF_8)
        assertTrue(text.contains("android:allowBackup=\"false\""))
        assertTrue(text.contains("dataExtractionRules"))
        assertTrue(text.contains("fullBackupContent"))
    }

    @Test
    fun 能接收分享文本和处理文本() {
        val text = manifest().readText(Charsets.UTF_8)
        assertTrue(text.contains("android.intent.action.SEND"))
        assertTrue(text.contains("android.intent.action.PROCESS_TEXT"))
    }
}
