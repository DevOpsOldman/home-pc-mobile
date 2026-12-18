package com.homepc.manage

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ShareConfigTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun saveEditAndRemoveShareWithoutPower() {
        compose.onNodeWithTag("tab-config").performClick()
        compose.onNodeWithTag("add-share").performClick()
        compose.onNodeWithTag("share-title").performTextReplacement("测试盘")
        compose.onNodeWithTag("share-letter").performTextReplacement("Z")
        compose.onNodeWithTag("share-script").performScrollTo().performTextReplacement("C:\\mount\\nas.ps1")
        compose.onNodeWithTag("share-remote").performScrollTo().performTextReplacement("\\\\192.168.1.10\\share")
        compose.onNodeWithTag("save-share").performScrollTo().performClick()

        compose.onNodeWithTag("share-z").assertIsDisplayed()
        compose.onNodeWithText("测试盘").assertIsDisplayed()
        val saved = localJson()
        assertTrue(saved.contains("测试盘"))
        assertTrue(saved.contains("Z:"))
        assertTrue(saved.contains("192.168.1.10"))

        compose.onNodeWithTag("share-z").performClick()
        compose.onNodeWithTag("share-title").performTextReplacement("公司共享盘")
        compose.onNodeWithTag("share-letter").performTextReplacement("Y:")
        compose.onNodeWithTag("save-share").performScrollTo().performClick()
        compose.onNodeWithTag("share-y").assertIsDisplayed()
        compose.onNodeWithText("公司共享盘").assertIsDisplayed()
        assertTrue(localJson().contains("公司共享盘"))

        compose.onNodeWithTag("share-y").performClick()
        compose.onNodeWithTag("remove-share").performScrollTo().performClick()
        compose.onNodeWithTag("confirm-action").performClick()
        compose.onNodeWithText("还没有共享盘。名称、盘符和挂载脚本要一起填。").assertIsDisplayed()
        assertFalse(File(filesDir(), "local.json").exists())

        compose.onNodeWithTag("edit-workstation").performClick()
        compose.onNodeWithTag("ws-name").performTextReplacement("示例工作站")
        compose.onNodeWithTag("ws-pc").performTextReplacement("DESKTOP-EXAMPLE")
        compose.onNodeWithTag("ws-host").performTextReplacement("192.168.1.100")
        compose.onNodeWithTag("ws-port").performTextReplacement("22")
        compose.onNodeWithTag("ws-user").performTextReplacement("Administrator")
        compose.onNodeWithTag("ws-mac").performScrollTo().performTextReplacement("AA:BB:CC:DD:EE:FF")
        compose.onNodeWithTag("ws-broadcast").performScrollTo().performTextReplacement("192.168.1.255")
        compose.onNodeWithTag("save-workstation").performScrollTo().performClick()

        compose.onNodeWithTag("tab-use").performClick()
        compose.onNodeWithText("示例工作站 · DESKTOP-EXAMPLE").assertIsDisplayed()
        compose.onNodeWithTag("power-on").assertIsDisplayed()
        compose.onNodeWithTag("power-off").assertIsDisplayed()
        assertTrue(File(filesDir(), "workstation.json").readText().contains("AABBCCDDEEFF"))
    }

    @Test
    fun incompleteShareStaysOnForm() {
        compose.onNodeWithTag("tab-config").performClick()
        compose.onNodeWithTag("add-share").performClick()
        compose.onNodeWithTag("share-title").performTextReplacement("只有名称")
        compose.onNodeWithTag("save-share").performScrollTo().performClick()
        compose.onNodeWithTag("banner").assertIsDisplayed()
        compose.onNodeWithText("共享盘的名称、盘符、脚本要一起填。盘符写成 Z: 这样。").assertIsDisplayed()
    }

    private fun filesDir(): File =
        InstrumentationRegistry.getInstrumentation().targetContext.filesDir

    private fun localJson(): String = File(filesDir(), "local.json").readText()
}
