package com.homepc.manage

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class NasTransferTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun uploadAndDownloadNasShare() {
        compose.onNodeWithTag("tab-config").performClick()
        compose.onNodeWithTag("add-share").performClick()
        compose.onNodeWithTag("share-title").performTextReplacement("NAS共享盘")
        compose.onNodeWithTag("share-letter").performTextReplacement("Z")
        compose.onNodeWithTag("share-script").performTextReplacement("mount-nas-share.ps1")
        compose.onNodeWithTag("share-remote").performTextReplacement("\\\\192.168.1.10\\share")
        compose.onNodeWithTag("sftp-host").performScrollTo().performTextReplacement("sftp.example.com")
        compose.onNodeWithTag("sftp-port").performScrollTo().performTextReplacement("22")
        compose.onNodeWithTag("sftp-user").performScrollTo().performTextReplacement("sftpuser")
        compose.onNodeWithTag("sftp-dir").performScrollTo().performTextReplacement("/share")
        compose.onNodeWithTag("save-share").performScrollTo().performClick()

        compose.onNodeWithTag("tab-use").performClick()
        compose.onNodeWithTag("files-z").performClick()
        try {
            compose.waitUntil(timeoutMillis = 30_000) {
                compose.onAllNodesWithText("readme.txt").fetchSemanticsNodes().isNotEmpty()
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("没有列出共享盘。页面提示：${bannerText()}", timeout)
        }
        compose.onNodeWithText("readme.txt").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("open-upload").performClick()
        compose.onNodeWithTag("upload-name").performTextReplacement("phone-upload-test.txt")
        compose.onNodeWithTag("upload-body").performTextReplacement("phone-upload-ok")
        compose.onNodeWithTag("upload-file").performClick()
        try {
            compose.waitUntil(timeoutMillis = 30_000) {
                compose.onAllNodesWithTag("download-phone-upload-test.txt").fetchSemanticsNodes().isNotEmpty()
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("上传后没有出现文件。页面提示：${bannerText()}", timeout)
        }

        compose.onNodeWithTag("download-phone-upload-test.txt").performScrollTo().performClick()
        try {
            compose.waitUntil(timeoutMillis = 30_000) {
                bannerText().contains("已下载 phone-upload-test.txt")
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("下载没有完成。页面提示：${bannerText()}", timeout)
        }
        val saved = File(filesDir(), "downloads/phone-upload-test.txt")
        assertEquals("phone-upload-ok", saved.readText().trim())
    }

    private fun bannerText(): String =
        compose.onAllNodesWithTag("banner").fetchSemanticsNodes().joinToString(" | ") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty()
        }

    private fun filesDir(): File =
        InstrumentationRegistry.getInstrumentation().targetContext.filesDir
}
