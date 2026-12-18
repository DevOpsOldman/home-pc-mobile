package com.homepc.manage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

const val GITHUB_MOBILE_REPO = "DevOpsOldman/home-pc-mobile"

data class AppRelease(
    val version: String,
    val tag: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
)

sealed interface UpdateCheck {
    data object UpToDate : UpdateCheck
    data class Available(val release: AppRelease) : UpdateCheck
    data class Failed(val message: String) : UpdateCheck
}

fun currentAppVersion(context: Context): String {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    return info.versionName?.trim().orEmpty().ifBlank { "0" }
}

fun checkGithubUpdate(currentVersion: String, repo: String = GITHUB_MOBILE_REPO): UpdateCheck {
    return try {
        val release = fetchLatestRelease(repo) ?: return UpdateCheck.Failed("GitHub 上还没有手机端发布（$repo）")
        if (!isNewerVersion(release.version, currentVersion)) {
            UpdateCheck.UpToDate
        } else {
            UpdateCheck.Available(release)
        }
    } catch (error: Exception) {
        UpdateCheck.Failed(error.message ?: "检查更新失败")
    }
}

fun downloadApk(release: AppRelease, target: File): File {
    target.parentFile?.mkdirs()
    val connection = openGithub(release.apkUrl)
    try {
        if (connection.responseCode !in 200..299) {
            error("下载失败 HTTP ${connection.responseCode}")
        }
        connection.inputStream.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    } finally {
        connection.disconnect()
    }
    if (!target.isFile || target.length() < 1024) {
        target.delete()
        error("下载的安装包无效")
    }
    return target
}

fun installApk(context: Context, apk: File) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        error("请先允许安装未知应用，然后再点更新")
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

fun isNewerVersion(remote: String, local: String): Boolean =
    compareVersion(versionTuple(remote), versionTuple(local)) > 0

private fun versionTuple(text: String): List<Int> {
    val cleaned = text.trim().removePrefix("v").removePrefix("V")
    val parts = cleaned.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
    return if (parts.isEmpty()) listOf(0) else parts
}

private fun compareVersion(remote: List<Int>, local: List<Int>): Int {
    val size = maxOf(remote.size, local.size)
    for (index in 0 until size) {
        val left = remote.getOrElse(index) { 0 }
        val right = local.getOrElse(index) { 0 }
        if (left != right) return left.compareTo(right)
    }
    return 0
}

private fun fetchLatestRelease(repo: String): AppRelease? {
    val connection = openGithub("https://api.github.com/repos/$repo/releases/latest")
    try {
        val code = connection.responseCode
        if (code == 404) return null
        if (code !in 200..299) {
            val body = connection.errorStream?.bufferedReader()?.readText().orEmpty()
            error("GitHub HTTP $code${if (body.isBlank()) "" else "：$body"}")
        }
        val json = JSONObject(connection.inputStream.bufferedReader().readText())
        val tag = json.optString("tag_name").ifBlank { json.optString("name") }
        val version = tag.removePrefix("v").removePrefix("V").ifBlank { return null }
        val assets = json.optJSONArray("assets") ?: return null
        var apkUrl = ""
        var apkName = ""
        var apkSize = 0L
        for (index in 0 until assets.length()) {
            val asset = assets.getJSONObject(index)
            val name = asset.optString("name")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            apkName = name
            apkUrl = asset.optString("browser_download_url")
            apkSize = asset.optLong("size")
            if (name.contains("mobile", ignoreCase = true) || name.contains("manage", ignoreCase = true)) {
                break
            }
        }
        if (apkUrl.isBlank()) return null
        return AppRelease(
            version = version,
            tag = tag,
            notes = json.optString("body").trim(),
            apkUrl = apkUrl,
            apkName = apkName,
            apkSize = apkSize,
        )
    } finally {
        connection.disconnect()
    }
}

private fun openGithub(url: String): HttpURLConnection {
    var current = url
    var redirects = 0
    while (redirects < 5) {
        val connection = (URL(current).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "home-pc-mobile")
        }
        val code = connection.responseCode
        if (code in listOf(301, 302, 303, 307, 308)) {
            val next = connection.getHeaderField("Location")
            connection.disconnect()
            if (next.isNullOrBlank()) error("GitHub 重定向失败")
            current = next
            redirects += 1
        } else {
            return connection
        }
    }
    error("GitHub 重定向过多")
}
