package com.homepc.manage

data class Workstation(
    val name: String = "工作站",
    val pcName: String = "",
    val host: String = "",
    val port: Int = 0,
    val user: String = "",
    val sshHost: String = "yellowcow",
    val rdpPort: Int = 13389,
    val rdpRemote: Int = 23389,
    val reversePort: Int = 22423,
    val powerCommand: String = "/usr/local/bin/pc214",
    val mac: String = "",
    val broadcast: String = "192.168.1.255",
    val wolPort: Int = 9,
    val lanIp: String = "",
) {
    val enabled: Boolean
        get() = host.isNotBlank() && user.isNotBlank() && port in 1..65535

    val heading: String
        get() = if (pcName.isBlank()) name else "$name · $pcName"

    val canWake: Boolean
        get() = enabled && normalizeMac(mac) != null && broadcast.isNotBlank()
}

data class ShareLink(
    val key: String,
    val title: String,
    val letter: String,
    val script: String,
    val remotePrefix: String = "",
    val wanMatch: String = "",
    val offlineText: String = "",
    val sftpHost: String = "",
    val sftpPort: Int = 0,
    val sftpUser: String = "",
    val sftpDir: String = "",
) {
    val sftpReady: Boolean
        get() = sftpHost.isNotBlank() && sftpUser.isNotBlank() && sftpDir.isNotBlank() && sftpPort in 1..65535
}

fun normalizeLetter(text: String): String {
    val trimmed = text.trim().uppercase().trimEnd('\\')
    if (trimmed.length == 1 && trimmed[0] in 'A'..'Z') return "$trimmed:"
    if (trimmed.length == 2 && trimmed[0] in 'A'..'Z' && trimmed[1] == ':') return trimmed
    return ""
}

fun normalizeMac(text: String): String? {
    val hex = text.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
    if (hex.length != 12) return null
    return hex.uppercase()
}

fun magicPacket(mac: String): ByteArray {
    val normalized = normalizeMac(mac) ?: error("MAC 不正确")
    val address = ByteArray(6) { index ->
        normalized.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
    val packet = ByteArray(102)
    for (index in 0 until 6) packet[index] = 0xFF.toByte()
    for (copy in 0 until 16) {
        address.copyInto(packet, destinationOffset = 6 + copy * 6)
    }
    return packet
}

private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

sealed interface WorkstationParse {
    data object Clear : WorkstationParse
    data class Ready(val value: Workstation) : WorkstationParse
    data class Invalid(val message: String) : WorkstationParse
}

fun parseWorkstation(
    current: Workstation,
    name: String,
    pcName: String,
    host: String,
    portText: String,
    user: String,
    mac: String,
    broadcast: String,
    wolPortText: String,
    lanIp: String,
): WorkstationParse {
    val nameValue = name.trim()
    val pcValue = pcName.trim()
    val hostValue = host.trim()
    val userValue = user.trim()
    val portValue = portText.trim()
    val macValue = mac.trim()
    val broadcastValue = broadcast.trim()
    val wolValue = wolPortText.trim()
    val lanValue = lanIp.trim()
    val blank = listOf(nameValue, pcValue, hostValue, portValue, userValue, macValue, broadcastValue, wolValue, lanValue)
        .all { it.isEmpty() }
    if (blank) return WorkstationParse.Clear
    if (hostValue.isEmpty() || userValue.isEmpty() || portValue.isEmpty()) {
        return WorkstationParse.Invalid("要显示工作站，主机、端口和用户需要一起填。")
    }
    val port = portValue.toIntOrNull()
    if (port == null || port !in 1..65535) {
        return WorkstationParse.Invalid("端口要填 1 到 65535 的数字。")
    }
    val macHex = if (macValue.isEmpty()) "" else normalizeMac(macValue)
        ?: return WorkstationParse.Invalid("网卡 MAC 要写成 9C:7B:EF:29:2D:FE 这样。")
    if (broadcastValue.isNotEmpty() && !IPV4.matches(broadcastValue)) {
        return WorkstationParse.Invalid("广播地址要写成 IPv4，例如 192.168.1.255。")
    }
    if (lanValue.isNotEmpty() && !IPV4.matches(lanValue)) {
        return WorkstationParse.Invalid("局域网 IP 要写成 IPv4。")
    }
    val wolPort = if (wolValue.isEmpty()) 9 else wolValue.toIntOrNull()
    if (wolPort == null || wolPort !in 1..65535) {
        return WorkstationParse.Invalid("唤醒端口要填 1 到 65535 的数字。")
    }
    return WorkstationParse.Ready(
        current.copy(
            name = nameValue.ifBlank { "工作站" },
            pcName = pcValue,
            host = hostValue,
            port = port,
            user = userValue,
            mac = macHex ?: "",
            broadcast = broadcastValue.ifBlank { "192.168.1.255" },
            wolPort = wolPort,
            lanIp = lanValue,
        ),
    )
}

sealed interface ShareParse {
    data class Ready(val value: ShareLink) : ShareParse
    data class Invalid(val message: String) : ShareParse
}

fun parseShare(
    title: String,
    letterText: String,
    script: String,
    remotePrefix: String,
    wanMatch: String,
    offlineText: String,
    others: List<ShareLink>,
    sftpHost: String = "",
    sftpPortText: String = "",
    sftpUser: String = "",
    sftpDir: String = "",
): ShareParse {
    val titleValue = title.trim()
    val scriptValue = script.trim().trim('"')
    val remoteValue = remotePrefix.trim()
    val letter = normalizeLetter(letterText)
    if (titleValue.isEmpty() || letter.isEmpty() || scriptValue.isEmpty()) {
        return ShareParse.Invalid("共享盘的名称、盘符、脚本要一起填。盘符写成 Z: 这样。")
    }
    val key = letter[0].lowercase()
    if (others.any { it.key == key || it.letter.equals(letter, ignoreCase = true) }) {
        return ShareParse.Invalid("$letter 重复了。")
    }
    val hostValue = sftpHost.trim()
    val userValue = sftpUser.trim()
    val dirValue = sftpDir.trim()
    val portValue = sftpPortText.trim()
    val sftpBlank = hostValue.isEmpty() && userValue.isEmpty() && dirValue.isEmpty() && portValue.isEmpty()
    val sftpPort = if (sftpBlank) {
        0
    } else if (hostValue.isEmpty() || userValue.isEmpty() || dirValue.isEmpty()) {
        return ShareParse.Invalid("SFTP 主机、用户、目录要一起填。")
    } else {
        val parsed = if (portValue.isEmpty()) 22 else portValue.toIntOrNull()
        if (parsed == null || parsed !in 1..65535) {
            return ShareParse.Invalid("SFTP 端口要填 1 到 65535 的数字。")
        }
        parsed
    }
    return ShareParse.Ready(
        ShareLink(
            key = key,
            title = titleValue,
            letter = letter,
            script = scriptValue,
            remotePrefix = remoteValue,
            wanMatch = wanMatch,
            offlineText = offlineText,
            sftpHost = if (sftpBlank) "" else hostValue,
            sftpPort = sftpPort,
            sftpUser = if (sftpBlank) "" else userValue,
            sftpDir = if (sftpBlank) "" else dirValue,
        ),
    )
}
