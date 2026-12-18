package com.homepc.manage

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class HomeUi(
    val workstation: Workstation = Workstation(),
    val shares: List<ShareLink> = emptyList(),
    val password: String = "",
    val banner: String = "",
    val busy: Boolean = false,
    val powerStatus: PowerStatus = PowerStatus.Unknown,
    val powerHint: String = "",
    val appVersion: String = "",
    val updateBusy: Boolean = false,
    val updateBanner: String = "",
    val availableUpdate: AppRelease? = null,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val store = ConfigStore(app.filesDir)
    private val _state = MutableStateFlow(HomeUi(appVersion = currentAppVersion(app)))
    val state: StateFlow<HomeUi> = _state
    private var statusJob: Job? = null
    private var statusWatchJob: Job? = null

    init {
        reload()
    }

    fun reload() {
        _state.update {
            it.copy(
                workstation = store.loadWorkstation(),
                shares = store.loadShares(),
                password = store.loadShutdownPassword(),
                banner = "",
                appVersion = currentAppVersion(getApplication()),
            )
        }
        refreshPowerStatus()
    }

    fun saveWorkstation(draft: WorkstationParse, password: String) {
        when (draft) {
            WorkstationParse.Clear -> {
                store.saveWorkstation(Workstation())
                store.saveShutdownPassword("")
            }
            is WorkstationParse.Invalid -> {
                _state.update { it.copy(banner = draft.message) }
                return
            }
            is WorkstationParse.Ready -> {
                store.saveWorkstation(draft.value)
                store.saveShutdownPassword(password)
            }
        }
        reload()
    }

    fun saveShare(share: ShareLink, replacingKey: String?) {
        val next = store.loadShares().filterNot { it.key == replacingKey || it.key == share.key } + share
        store.saveShares(next)
        reload()
    }

    fun removeShare(key: String) {
        store.saveShares(store.loadShares().filterNot { it.key == key })
        reload()
    }

    fun clearBanner() {
        _state.update { it.copy(banner = "") }
    }

    fun startPowerWatch() {
        statusWatchJob?.cancel()
        statusWatchJob = viewModelScope.launch {
            refreshPowerStatus(waitMs = 0)
            while (isActive) {
                delay(15_000)
                refreshPowerStatus(waitMs = 0)
            }
        }
    }

    fun stopPowerWatch() {
        statusWatchJob?.cancel()
        statusWatchJob = null
    }

    fun refreshPowerStatus(waitMs: Long = 0) {
        val current = _state.value
        if (!current.workstation.enabled) {
            _state.update {
                it.copy(powerStatus = PowerStatus.Unknown, powerHint = "先配置工作站")
            }
            return
        }
        val nas = current.shares.firstOrNull { it.sftpReady }
        if (nas == null) {
            _state.update {
                it.copy(powerStatus = PowerStatus.Unknown, powerHint = "先配好共享盘 SFTP")
            }
            return
        }
        statusJob?.cancel()
        statusJob = viewModelScope.launch(Dispatchers.IO) {
            if (waitMs > 0) delay(waitMs)
            _state.update {
                it.copy(powerStatus = PowerStatus.Checking, powerHint = "正在查询开关机状态")
            }
            try {
                val status = queryPowerStatus(current.workstation, nas, nasKeyFile())
                _state.update {
                    it.copy(
                        powerStatus = status,
                        powerHint = when (status) {
                            PowerStatus.On -> "工作站已开机"
                            PowerStatus.Off -> "工作站已关机"
                            else -> ""
                        },
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        powerStatus = PowerStatus.Unknown,
                        powerHint = error.message ?: "查不到状态",
                    )
                }
            }
        }
    }

    fun turnOn() {
        val current = _state.value
        val workstation = current.workstation
        if (!workstation.enabled) {
            _state.update { it.copy(banner = "先配置工作站。") }
            return
        }
        val nas = current.shares.firstOrNull { it.sftpReady }
        if (nas == null) {
            _state.update { it.copy(banner = "开机要经 NAS，先配好共享盘 SFTP。") }
            return
        }
        runPower("正在通过 NAS 发送唤醒包") {
            val detail = sendWake(workstation, nas, nasKeyFile())
            if (detail.contains("已发送")) detail else "已发送唤醒包 · $detail"
        }
        refreshPowerStatus(waitMs = 8_000)
    }

    fun turnOff() {
        val current = _state.value
        if (!current.workstation.enabled) {
            _state.update { it.copy(banner = "先配置工作站。") }
            return
        }
        val nas = current.shares.firstOrNull { it.sftpReady }
        if (nas == null) {
            _state.update { it.copy(banner = "关机要经 NAS，先配好共享盘 SFTP。") }
            return
        }
        runPower("正在通过 NAS 发送关机命令") {
            val detail = sendShutdown(current.workstation, nas, nasKeyFile())
            if (detail.contains("已发送")) detail else "已发送关机命令 · $detail"
        }
        refreshPowerStatus(waitMs = 5_000)
    }

    fun checkForUpdate() {
        if (_state.value.updateBusy) return
        _state.update {
            it.copy(updateBusy = true, updateBanner = "正在检查更新", availableUpdate = null)
        }
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = checkGithubUpdate(_state.value.appVersion)) {
                UpdateCheck.UpToDate ->
                    _state.update {
                        it.copy(
                            updateBusy = false,
                            updateBanner = "已是最新版本 ${it.appVersion}",
                            availableUpdate = null,
                        )
                    }
                is UpdateCheck.Available ->
                    _state.update {
                        it.copy(
                            updateBusy = false,
                            updateBanner = "发现 ${result.release.version}，可下载安装",
                            availableUpdate = result.release,
                        )
                    }
                is UpdateCheck.Failed ->
                    _state.update {
                        it.copy(
                            updateBusy = false,
                            updateBanner = result.message,
                            availableUpdate = null,
                        )
                    }
            }
        }
    }

    fun installPendingUpdate() {
        val release = _state.value.availableUpdate
        if (release == null) {
            _state.update { it.copy(updateBanner = "先检查更新") }
            return
        }
        if (_state.value.updateBusy) return
        _state.update { it.copy(updateBusy = true, updateBanner = "正在下载 ${release.version}") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val apk = File(
                    getApplication<Application>().cacheDir,
                    "updates/${release.apkName.ifBlank { "app.apk" }}",
                )
                downloadApk(release, apk)
                _state.update { it.copy(updateBusy = false, updateBanner = "下载完成，正在打开安装") }
                installApk(getApplication(), apk)
            } catch (error: Exception) {
                _state.update {
                    it.copy(updateBusy = false, updateBanner = error.message ?: "更新失败")
                }
            }
        }
    }

    private fun nasKeyFile(): File = File(getApplication<Application>().filesDir, "nas_key")

    private fun runPower(pending: String, block: () -> String) {
        _state.update { it.copy(busy = true, banner = pending) }
        viewModelScope.launch(Dispatchers.IO) {
            val message = try {
                block()
            } catch (error: Exception) {
                error.message ?: "没有完成"
            }
            _state.update { it.copy(busy = false, banner = message) }
        }
    }
}
