package com.homepc.manage

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.SftpException
import java.io.File
import java.util.Vector

data class NasEntry(
    val name: String,
    val directory: Boolean,
    val size: Long,
)

class NasClient(root: File) {
    private val keyFile = File(root, "nas_key")

    fun list(share: ShareLink, relativeDir: String = ""): List<NasEntry> = withSftp(share) { channel ->
        channel.cd(absoluteDir(share, relativeDir))
        @Suppress("UNCHECKED_CAST")
        val raw = channel.ls(".") as Vector<ChannelSftp.LsEntry>
        raw.mapNotNull { entry ->
            val name = entry.filename
            if (name == "." || name == "..") return@mapNotNull null
            NasEntry(
                name = name,
                directory = entry.attrs.isDir,
                size = entry.attrs.size,
            )
        }.sortedWith(compareByDescending<NasEntry> { it.directory }.thenBy { it.name.lowercase() })
    }

    fun download(share: ShareLink, relativePath: String, dest: File) {
        withSftp(share) { channel ->
            dest.parentFile?.mkdirs()
            channel.get(absolutePath(share, relativePath), dest.absolutePath)
        }
    }

    internal fun upload(
        share: ShareLink, relativeDir: String, source: UploadSource,
        overwrite: Boolean, checkActive: () -> Unit,
    ): UploadResult = withSftp(share) { channel ->
        channel.cd(absoluteDir(share, relativeDir))
        SftpDirectory(channel).upload(source, overwrite, checkActive)
    }

    private fun absoluteDir(share: ShareLink, relativeDir: String): String {
        val base = share.sftpDir.trimEnd('/')
        val relative = relativeDir.trim('/').trim()
        return if (relative.isEmpty()) base else "$base/$relative"
    }

    private fun absolutePath(share: ShareLink, relativePath: String): String {
        val path = relativePath.trim('/').trim()
        if (path.isEmpty()) error("文件路径不能为空。")
        return "${share.sftpDir.trimEnd('/')}/$path"
    }

    private fun <T> withSftp(share: ShareLink, block: (ChannelSftp) -> T): T {
        if (!keyFile.isFile) error("手机上还没有 NAS 私钥。")
        if (!share.sftpReady) error("先填写 SFTP 主机、端口、用户和目录。")
        val jsch = JSch()
        jsch.addIdentity(keyFile.absolutePath)
        val session = jsch.getSession(share.sftpUser, share.sftpHost, share.sftpPort)
        session.setConfig("StrictHostKeyChecking", "no")
        session.connect(20000)
        try {
            val channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(20000)
            try {
                return block(channel)
            } finally {
                channel.disconnect()
            }
        } finally {
            session.disconnect()
        }
    }
}

private class SftpDirectory(private val channel: ChannelSftp) : UploadDirectory {
    override fun exists(name: String): Boolean = try {
        val attrs = channel.lstat(name)
        check(attrs.isReg) { "同名目标不是普通文件，请改名。" }
        true
    } catch (e: SftpException) {
        if (e.id != ChannelSftp.SSH_FX_NO_SUCH_FILE) throw e
        false
    }

    override fun createTemp(name: String) = channel.put(name)

    override fun publish(temp: String, name: String, overwrite: Boolean) {
        // JSch switches rename to POSIX replace when advertised. A hard link
        // publishes a new name exclusively even if another client races us.
        val posix = channel.getExtension("posix-rename@openssh.com") == "1"
        when {
            overwrite -> {
                check(posix) { "服务器不支持安全覆盖，请改名上传。" }
                channel.rename(temp, name)
            }
            !posix -> channel.rename(temp, name) // SFTP v3 fails if target exists
            else -> {
                check(channel.getExtension("hardlink@openssh.com") == "1") {
                    "服务器不支持安全新建文件。"
                }
                channel.hardlink(channel.pwd().trimEnd('/') + "/" + temp, name)
            }
        }
    }

    override fun removeTemp(name: String) = channel.rm(name)
}
