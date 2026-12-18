package com.homepc.manage

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import java.io.ByteArrayInputStream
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

    fun upload(share: ShareLink, relativeDir: String, name: String, bytes: ByteArray) {
        if (name.isBlank() || name.contains('/') || name.contains('\\')) error("文件名不能带路径。")
        withSftp(share) { channel ->
            channel.cd(absoluteDir(share, relativeDir))
            channel.put(ByteArrayInputStream(bytes), name, ChannelSftp.OVERWRITE)
        }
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
