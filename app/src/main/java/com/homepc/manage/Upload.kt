package com.homepc.manage

import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

internal data class UploadSource(val name: String, val size: Long?, val open: () -> InputStream) {
    companion object {
        fun text(name: String, body: String): UploadSource {
            val bytes = body.toByteArray(Charsets.UTF_8)
            return UploadSource(name, bytes.size.toLong()) { bytes.inputStream() }
        }
    }
}

internal fun validUploadName(name: String) =
    name.isNotBlank() && name != "." && name != ".." &&
        name.none { it in "/\\*?" || it.isISOControl() || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' } &&
        name.toByteArray().size <= 255

internal sealed interface UploadResult {
    data object ConfirmOverwrite : UploadResult
    data class Uploaded(val bytes: Long) : UploadResult
}

internal interface UploadDirectory {
    fun exists(name: String): Boolean
    fun createTemp(name: String): OutputStream
    fun publish(temp: String, name: String, overwrite: Boolean)
    fun removeTemp(name: String)
}

internal fun UploadDirectory.upload(
    source: UploadSource,
    overwrite: Boolean,
    checkActive: () -> Unit,
): UploadResult {
    val name = source.name
    require(validUploadName(name)) { "文件名无效，请改名后再试。" }
    if (exists(name) && !overwrite) return UploadResult.ConfirmOverwrite
    val temp = ".upload-${UUID.randomUUID()}.part"
    var staged = false
    try {
        val bytes = source.open().use { input ->
            checkActive()
            staged = true
            createTemp(temp).use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    checkActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(count > 0) { "文件读取中断。" }
                    output.write(buffer, 0, count)
                    total += count
                }
                total
            }
        }
        check(source.size == null || source.size == bytes) { "文件大小发生变化，请重新选择。" }
        checkActive()
        if (exists(name) && !overwrite) return UploadResult.ConfirmOverwrite
        checkActive()
        publish(temp, name, overwrite)
        return UploadResult.Uploaded(bytes)
    } finally {
        if (staged) runCatching { removeTemp(temp) }
    }
}
