package com.homepc.manage

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ConfigStore(private val root: File) {
    private val workstationFile = File(root, "workstation.json")
    private val localFile = File(root, "local.json")
    private val secretFile = File(root, "shutdown.secret")

    fun loadWorkstation(): Workstation {
        val data = readObject(workstationFile) ?: return Workstation()
        return Workstation(
            name = data.optString("name").ifBlank { "工作站" },
            pcName = data.optString("pc_name"),
            host = data.optString("host"),
            port = data.optInt("port"),
            user = data.optString("user"),
            sshHost = data.optString("ssh_host").ifBlank { "yellowcow" },
            rdpPort = data.optInt("rdp_port", 13389),
            rdpRemote = data.optInt("rdp_remote", 23389),
            reversePort = data.optInt("reverse_port", 22423),
            powerCommand = data.optString("power_command").ifBlank { "/usr/local/bin/pc214" },
            mac = data.optString("mac"),
            broadcast = data.optString("broadcast").ifBlank { "192.168.1.255" },
            wolPort = data.optInt("wol_port", 9),
            lanIp = data.optString("lan_ip"),
        )
    }

    fun saveWorkstation(workstation: Workstation) {
        if (!workstation.enabled) {
            workstationFile.delete()
            return
        }
        val payload = JSONObject()
            .put("name", workstation.name)
            .put("pc_name", workstation.pcName)
            .put("host", workstation.host)
            .put("port", workstation.port)
            .put("user", workstation.user)
            .put("ssh_host", workstation.sshHost)
            .put("rdp_port", workstation.rdpPort)
            .put("rdp_remote", workstation.rdpRemote)
            .put("reverse_port", workstation.reversePort)
            .put("power_command", workstation.powerCommand)
            .put("mac", workstation.mac)
            .put("broadcast", workstation.broadcast)
            .put("wol_port", workstation.wolPort)
            .put("lan_ip", workstation.lanIp)
        workstationFile.writeText(payload.toString(2) + "\n")
    }

    fun loadShares(): List<ShareLink> {
        val data = readObject(localFile) ?: return emptyList()
        val raw = data.optJSONArray("shares") ?: return emptyList()
        return buildList {
            for (index in 0 until raw.length()) {
                val item = raw.optJSONObject(index) ?: continue
                val letter = normalizeLetter(item.optString("letter"))
                val script = item.optString("script").trim()
                val title = item.optString("title").trim()
                val key = item.optString("key").trim().lowercase().ifBlank {
                    if (letter.isEmpty()) "" else letter[0].lowercase()
                }
                if (key.isEmpty() || letter.isEmpty() || script.isEmpty() || title.isEmpty()) continue
                add(
                    ShareLink(
                        key = key,
                        title = title,
                        letter = letter,
                        script = script,
                        remotePrefix = item.optString("remote_prefix"),
                        wanMatch = item.optString("wan_match"),
                        offlineText = item.optString("offline_text"),
                        sftpHost = item.optString("sftp_host"),
                        sftpPort = item.optInt("sftp_port"),
                        sftpUser = item.optString("sftp_user"),
                        sftpDir = item.optString("sftp_dir"),
                    ),
                )
            }
        }
    }

    fun saveShares(shares: List<ShareLink>) {
        if (shares.isEmpty()) {
            localFile.delete()
            return
        }
        val array = JSONArray()
        shares.forEach { share ->
            array.put(
                JSONObject()
                    .put("key", share.key)
                    .put("title", share.title)
                    .put("letter", share.letter)
                    .put("script", share.script)
                    .put("remote_prefix", share.remotePrefix)
                    .put("wan_match", share.wanMatch)
                    .put("offline_text", share.offlineText)
                    .put("sftp_host", share.sftpHost)
                    .put("sftp_port", share.sftpPort)
                    .put("sftp_user", share.sftpUser)
                    .put("sftp_dir", share.sftpDir),
            )
        }
        localFile.writeText(JSONObject().put("shares", array).toString(2) + "\n")
    }

    fun loadShutdownPassword(): String =
        if (secretFile.isFile) secretFile.readText() else ""

    fun saveShutdownPassword(password: String) {
        if (password.isEmpty()) secretFile.delete() else secretFile.writeText(password)
    }

    private fun readObject(file: File): JSONObject? {
        if (!file.isFile) return null
        return try {
            JSONObject(file.readText())
        } catch (_: Exception) {
            null
        }
    }
}
