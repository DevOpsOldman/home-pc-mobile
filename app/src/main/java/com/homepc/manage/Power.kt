package com.homepc.manage

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import java.io.ByteArrayOutputStream
import java.io.File

enum class PowerStatus {
    Unknown,
    Checking,
    On,
    Off,
}

fun sendWake(workstation: Workstation, nas: ShareLink, keyFile: File): String {
    return runNasPower(workstation, nas, keyFile, "on")
}

fun sendShutdown(workstation: Workstation, nas: ShareLink, keyFile: File): String {
    return runNasPower(workstation, nas, keyFile, "off")
}

fun queryPowerStatus(workstation: Workstation, nas: ShareLink, keyFile: File): PowerStatus {
    // pc214 status prints a plain "on" or "off" line.
    val last = runNasPower(workstation, nas, keyFile, "status")
        .lineSequence()
        .map { it.trim().lowercase() }
        .lastOrNull { it.isNotEmpty() }
        .orEmpty()
    return when (last) {
        "on" -> PowerStatus.On
        "off" -> PowerStatus.Off
        else -> error("状态无法识别：$last")
    }
}

private fun runNasPower(
    workstation: Workstation,
    nas: ShareLink,
    keyFile: File,
    action: String,
): String {
    if (!keyFile.isFile) error("手机上还没有 NAS 私钥。")
    if (!nas.sftpReady) error("先配置可用的 NAS SFTP，开机/关机要经 NAS 发命令。")
    val command = "${workstation.powerCommand.ifBlank { "/usr/local/bin/pc214" }} $action"
    val jsch = JSch()
    jsch.addIdentity(keyFile.absolutePath)
    val session = jsch.getSession(nas.sftpUser, nas.sftpHost, nas.sftpPort)
    session.setConfig("StrictHostKeyChecking", "no")
    session.connect(20000)
    try {
        val channel = session.openChannel("exec") as ChannelExec
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()
        channel.setCommand(command)
        channel.outputStream = stdout
        channel.setErrStream(stderr)
        channel.connect(20000)
        val deadline = System.currentTimeMillis() + 20_000
        while (!channel.isClosed && System.currentTimeMillis() < deadline) {
            Thread.sleep(100)
        }
        channel.disconnect()
        val output = (stdout.toString("UTF-8") + stderr.toString("UTF-8")).trim()
        if (channel.exitStatus != 0) {
            error(output.ifBlank { "NAS 执行失败（exit ${channel.exitStatus}）" })
        }
        return output.ifBlank {
            when (action) {
                "on" -> "已发送唤醒包"
                "off" -> "已发送关机命令"
                else -> ""
            }
        }
    } finally {
        session.disconnect()
    }
}
