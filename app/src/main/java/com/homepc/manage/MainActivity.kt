package com.homepc.manage

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.ensureActive
import java.io.IOException
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val Bg = Color(0xFFF3F5F8)
private val Ink = Color(0xFF1B2430)
private val Muted = Color(0xFF5D6B7C)
private val Line = Color(0xFFE4E9F0)
private val Blue = Color(0xFF1D4ED8)
private val Green = Color(0xFF157A3C)
private val Red = Color(0xFFB91C1C)
private val Ghost = Color(0xFFEEF2F6)

private enum class Tab { Use, Config }

private sealed interface Page {
    data object Root : Page
    data object Workstation : Page
    data class Share(val key: String?) : Page
    data class Files(val key: String) : Page
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Blue,
                    onPrimary = Color.White,
                    error = Red,
                    background = Bg,
                    surface = Color.White,
                    onSurface = Ink,
                ),
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
                    val model: HomeViewModel = viewModel()
                    HomeApp(model)
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun HomeApp(model: HomeViewModel) {
    val state by model.state.collectAsState()
    var tab by remember { mutableStateOf(Tab.Use) }
    val pageSaver = Saver<Page, String>(
        save = { (it as? Page.Files)?.key },
        restore = { Page.Files(it) },
    )
    var page by rememberSaveable(stateSaver = pageSaver) { mutableStateOf<Page>(Page.Root) }

    Column(
        Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true },
    ) {
        when (val current = page) {
            Page.Root -> {
                TabBar(
                    tab = tab,
                    onUse = {
                        tab = Tab.Use
                        model.clearBanner()
                    },
                    onConfig = {
                        tab = Tab.Config
                        model.clearBanner()
                    },
                )
                when (tab) {
                    Tab.Use -> UsePage(
                        state = state,
                        onOpenFiles = { page = Page.Files(it) },
                        onOpenConfig = { tab = Tab.Config },
                        onTurnOn = model::turnOn,
                        onTurnOff = model::turnOff,
                        onRefreshStatus = { model.refreshPowerStatus() },
                        onStartWatch = model::startPowerWatch,
                        onStopWatch = model::stopPowerWatch,
                    )
                    Tab.Config -> ConfigPage(
                        state = state,
                        onWorkstation = { page = Page.Workstation },
                        onShare = { page = Page.Share(it) },
                        onCheckUpdate = model::checkForUpdate,
                        onInstallUpdate = model::installPendingUpdate,
                    )
                }
            }
            Page.Workstation -> WorkstationPage(
                state = state,
                onBack = { page = Page.Root },
                onSave = { draft, password ->
                    val invalid = draft is WorkstationParse.Invalid
                    model.saveWorkstation(draft, password)
                    if (!invalid) page = Page.Root
                },
            )
            is Page.Share -> SharePage(
                state = state,
                editingKey = current.key,
                onBack = { page = Page.Root },
                onSave = { share ->
                    model.saveShare(share, current.key)
                    page = Page.Root
                },
                onRemove = {
                    current.key?.let(model::removeShare)
                    page = Page.Root
                },
            )
            is Page.Files -> {
                val share = state.shares.firstOrNull { it.key == current.key }
                if (share == null) {
                    page = Page.Root
                } else {
                    FilesPage(share = share, onBack = { page = Page.Root })
                }
            }
        }
    }
}

@Composable
private fun TabBar(tab: Tab, onUse: () -> Unit, onConfig: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            "功能管理",
            color = Ink,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("app-title"),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabButton("使用", tab == Tab.Use, Modifier.weight(1f).testTag("tab-use"), onUse)
            TabButton("配置", tab == Tab.Config, Modifier.weight(1f).testTag("tab-config"), onConfig)
        }
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Blue else Ghost,
            contentColor = if (selected) Color.White else Ink,
        ),
    ) { Text(label) }
}

@Composable
private fun UsePage(
    state: HomeUi,
    onOpenFiles: (String) -> Unit,
    onOpenConfig: () -> Unit,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    onRefreshStatus: () -> Unit,
    onStartWatch: () -> Unit,
    onStopWatch: () -> Unit,
) {
    var confirmOn by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onStartWatch()
        onDispose { onStopWatch() }
    }
    PageColumn {
        Banner(
            state.banner,
            danger = state.banner.isNotBlank() && !state.banner.startsWith("已发送"),
        )
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (state.workstation.enabled) state.workstation.heading else "工作站",
                        color = Ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("workstation-heading"),
                    )
                    if (state.workstation.enabled) {
                        Spacer(Modifier.height(6.dp))
                        PowerStatusRow(state.powerStatus, state.powerHint)
                    }
                }
                if (state.workstation.enabled) {
                    TextButton(
                        onClick = onRefreshStatus,
                        enabled = !state.busy && state.powerStatus != PowerStatus.Checking,
                        modifier = Modifier.testTag("refresh-power-status"),
                    ) { Text("刷新") }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (state.workstation.enabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { confirmOn = true },
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f).height(56.dp).testTag("power-on"),
                        colors = ButtonDefaults.buttonColors(containerColor = Green),
                    ) { Text("开机", fontSize = 18.sp) }
                    Button(
                        onClick = { confirmOff = true },
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f).height(56.dp).testTag("power-off"),
                        colors = ButtonDefaults.buttonColors(containerColor = Red),
                    ) { Text("关机", fontSize = 18.sp) }
                }
            } else {
                Text("还没有工作站。到配置页填好后再回来开关机。", color = Muted, fontSize = 14.sp)
                TextButton(onClick = onOpenConfig, modifier = Modifier.testTag("goto-config-ws")) {
                    Text("去配置")
                }
            }
        }
        SectionCard {
            Text("共享盘", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            if (state.shares.isEmpty()) {
                Text("还没有共享盘。到配置页添加后，这里会直接打开文件。", color = Muted, fontSize = 14.sp)
                TextButton(onClick = onOpenConfig, modifier = Modifier.testTag("goto-config-share")) {
                    Text("去配置")
                }
            }
            state.shares.forEach { share ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(Ghost, RoundedCornerShape(10.dp))
                        .clickable { onOpenFiles(share.key) }
                        .testTag("files-${share.key}")
                        .padding(14.dp),
                ) {
                    Text(share.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        if (share.sftpReady) "打开文件" else "还没配 SFTP，先到配置页补上",
                        color = if (share.sftpReady) Blue else Muted,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
    if (confirmOn) {
        ConfirmDialog(
            title = "开机",
            body = "向工作站发送唤醒包。",
            confirm = "确定开机",
            onDismiss = { confirmOn = false },
            onConfirm = {
                confirmOn = false
                onTurnOn()
            },
        )
    }
    if (confirmOff) {
        ConfirmDialog(
            title = "关机",
            body = "通过 SSH 在工作站上执行关机。",
            confirm = "确定关机",
            onDismiss = { confirmOff = false },
            onConfirm = {
                confirmOff = false
                onTurnOff()
            },
        )
    }
}

@Composable
private fun ConfigPage(
    state: HomeUi,
    onWorkstation: () -> Unit,
    onShare: (String?) -> Unit,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    PageColumn {
        Text("连接设置", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("这里只改连接信息。日常开关机和文件都在使用页。", color = Muted, fontSize = 13.sp)
        SectionCard {
            Text("版本", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "当前 ${state.appVersion} · 从 GitHub $GITHUB_MOBILE_REPO 检查更新",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.testTag("app-version"),
            )
            if (state.updateBanner.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Banner(state.updateBanner, danger = state.availableUpdate == null && !state.updateBanner.startsWith("已是"))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCheckUpdate,
                    enabled = !state.updateBusy,
                    modifier = Modifier.weight(1f).testTag("check-update"),
                ) { Text(if (state.updateBusy) "请稍等" else "检查更新") }
                if (state.availableUpdate != null) {
                    Button(
                        onClick = onInstallUpdate,
                        enabled = !state.updateBusy,
                        modifier = Modifier.weight(1f).testTag("install-update"),
                        colors = ButtonDefaults.buttonColors(containerColor = Green),
                    ) { Text("下载安装") }
                }
            }
        }
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("工作站", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.workstation.enabled) state.workstation.heading else "还没有配置",
                        color = Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.testTag("config-ws-summary"),
                    )
                }
                TextButton(onClick = onWorkstation, modifier = Modifier.testTag("edit-workstation")) {
                    Text(if (state.workstation.enabled) "编辑" else "添加")
                }
            }
        }
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("共享盘", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { onShare(null) }, modifier = Modifier.testTag("add-share")) {
                    Text("添加")
                }
            }
            if (state.shares.isEmpty()) {
                Text("还没有共享盘。名称、盘符和挂载脚本要一起填。", color = Muted, fontSize = 14.sp)
            }
            state.shares.forEach { share ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(Ghost, RoundedCornerShape(10.dp))
                        .clickable { onShare(share.key) }
                        .testTag("share-${share.key}")
                        .padding(12.dp),
                ) {
                    Text(share.title, color = Ink, fontWeight = FontWeight.SemiBold)
                    Text("${share.letter}    ${share.remotePrefix}", color = Muted, fontSize = 13.sp)
                    if (share.sftpReady) {
                        Text("${share.sftpUser}@${share.sftpHost}:${share.sftpPort}", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkstationPage(
    state: HomeUi,
    onBack: () -> Unit,
    onSave: (WorkstationParse, String) -> Unit,
) {
    val current = state.workstation
    var name by remember { mutableStateOf(if (current.enabled) current.name else "") }
    var pcName by remember { mutableStateOf(if (current.enabled) current.pcName else "") }
    var host by remember { mutableStateOf(current.host) }
    var port by remember { mutableStateOf(if (current.port == 0) "" else current.port.toString()) }
    var user by remember { mutableStateOf(current.user) }
    var mac by remember { mutableStateOf(formatMac(current.mac)) }
    var broadcast by remember { mutableStateOf(if (current.enabled) current.broadcast else "") }
    var wolPort by remember { mutableStateOf(if (current.enabled) current.wolPort.toString() else "") }
    var lanIp by remember { mutableStateOf(current.lanIp) }
    var password by remember { mutableStateOf(state.password) }
    var error by remember { mutableStateOf("") }
    FormScaffold(
        title = "工作站连接",
        onBack = onBack,
        saveTag = "save-workstation",
        onSave = {
            val parsed = parseWorkstation(current, name, pcName, host, port, user, mac, broadcast, wolPort, lanIp)
            if (parsed is WorkstationParse.Invalid) {
                error = parsed.message
            } else {
                error = ""
                onSave(parsed, password)
            }
        },
    ) {
        Text(
            "主机、端口、用户填好后，使用页会出现开机和关机。开机还要 MAC 和广播地址。",
            color = Muted,
            fontSize = 13.sp,
        )
        Banner(error.ifBlank { state.banner }, danger = error.isNotBlank() || state.banner.isNotBlank())
        Field("名称", name, "ws-name") { name = it }
        Field("电脑名", pcName, "ws-pc") { pcName = it }
        Field("主机", host, "ws-host") { host = it }
        Field("端口", port, "ws-port", KeyboardType.Number) { port = it }
        Field("用户", user, "ws-user") { user = it }
        Field("网卡 MAC", mac, "ws-mac") { mac = it }
        Field("广播地址", broadcast, "ws-broadcast") { broadcast = it }
        Field("唤醒端口", wolPort, "ws-wol", KeyboardType.Number) { wolPort = it }
        Field("局域网 IP", lanIp, "ws-lan") { lanIp = it }
        Field("关机密码（可选）", password, "ws-password", password = true) { password = it }
        Text("开机/关机经 NAS 的 pc214；密码可选留存，不参与当前开关机。", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SharePage(
    state: HomeUi,
    editingKey: String?,
    onBack: () -> Unit,
    onSave: (ShareLink) -> Unit,
    onRemove: () -> Unit,
) {
    val current = state.shares.firstOrNull { it.key == editingKey }
    var title by remember { mutableStateOf(current?.title.orEmpty()) }
    var letter by remember { mutableStateOf(current?.letter.orEmpty()) }
    var script by remember { mutableStateOf(current?.script.orEmpty()) }
    var remote by remember { mutableStateOf(current?.remotePrefix.orEmpty()) }
    var sftpHost by remember { mutableStateOf(current?.sftpHost.orEmpty()) }
    var sftpPort by remember {
        mutableStateOf(if (current?.sftpPort == 0 || current == null) "" else current.sftpPort.toString())
    }
    var sftpUser by remember { mutableStateOf(current?.sftpUser.orEmpty()) }
    var sftpDir by remember { mutableStateOf(current?.sftpDir.orEmpty()) }
    var error by remember { mutableStateOf("") }
    var confirmRemove by remember { mutableStateOf(false) }
    FormScaffold(
        title = if (current == null) "添加共享盘" else "共享盘",
        onBack = onBack,
        saveTag = "save-share",
        onSave = {
            val parsed = parseShare(
                title = title,
                letterText = letter,
                script = script,
                remotePrefix = remote,
                wanMatch = current?.wanMatch.orEmpty(),
                offlineText = current?.offlineText.orEmpty(),
                others = state.shares.filterNot { it.key == current?.key },
                sftpHost = sftpHost,
                sftpPortText = sftpPort,
                sftpUser = sftpUser,
                sftpDir = sftpDir,
            )
            when (parsed) {
                is ShareParse.Invalid -> error = parsed.message
                is ShareParse.Ready -> onSave(parsed.value)
            }
        },
        extra = {
            if (current != null) {
                TextButton(onClick = { confirmRemove = true }, modifier = Modifier.testTag("remove-share")) {
                    Text("去掉", color = Red)
                }
            }
        },
    ) {
        Text("名称、盘符、脚本要一起填。盘符写成 Z: 这样。", color = Muted, fontSize = 13.sp)
        Banner(error, danger = true)
        Field("名称", title, "share-title") { title = it }
        Field("盘符", letter, "share-letter") { letter = it }
        Field("脚本", script, "share-script") { script = it }
        Field("远程路径", remote, "share-remote") { remote = it }
        Text("手机文件管理走 SFTP。私钥只放在这台手机里。", color = Muted, fontSize = 12.sp)
        Field("SFTP 主机", sftpHost, "sftp-host") { sftpHost = it }
        Field("SFTP 端口", sftpPort, "sftp-port", KeyboardType.Number) { sftpPort = it }
        Field("SFTP 用户", sftpUser, "sftp-user") { sftpUser = it }
        Field("SFTP 目录", sftpDir, "sftp-dir") { sftpDir = it }
    }
    if (confirmRemove) {
        ConfirmDialog(
            title = "去掉共享盘",
            body = "只从这台手机的配置里去掉，不会立刻卸掉已经挂上的盘。",
            confirm = "确定去掉",
            onDismiss = { confirmRemove = false },
            onConfirm = {
                confirmRemove = false
                onRemove()
            },
        )
    }
}

private fun ContentResolver.document(uri: Uri): UploadSource {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT) { "请选择系统文档。" }
    val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
    var name = ""
    var size: Long? = null
    query(uri, columns, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val n = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val s = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (n >= 0) name = cursor.getString(n).orEmpty().takeIf(::validUploadName).orEmpty()
            if (s >= 0 && !cursor.isNull(s)) size = cursor.getLong(s).takeIf { it >= 0 }
        }
    }
    return UploadSource(name, size) {
        openInputStream(uri) ?: throw IOException("无法打开文件，请重新选择。")
    }
}

@Composable
private fun FilesPage(share: ShareLink, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { NasClient(context.filesDir) }
    var relativeDir by rememberSaveable(share.key) { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<NasEntry>>(emptyList()) }
    var banner by remember { mutableStateOf("正在读取") }
    var busy by remember { mutableStateOf(false) }
    var showUpload by remember { mutableStateOf(false) }
    var uploadName by remember { mutableStateOf("") }
    var uploadBody by remember { mutableStateOf("") }
    var uploadError by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<UploadSource?>(null) }
    var pending by remember { mutableStateOf<UploadSource?>(null) }
    var reading by remember { mutableStateOf(false) }
    var bannerDanger by remember { mutableStateOf(false) }

    fun reload(success: String = "") {
        busy = true
        banner = success.ifEmpty { "正在读取" }
        bannerDanger = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { client.list(share, relativeDir) }
            }
            busy = false
            result.onSuccess {
                entries = it
                banner = success.ifEmpty {
                    if (relativeDir.isBlank()) "共 ${it.size} 项" else "$relativeDir · ${it.size} 项"
                }
                bannerDanger = false
            }.onFailure {
                banner = if (success.isNotEmpty()) "$success，但刷新目录失败。" else
                    "${it.javaClass.simpleName}: ${it.message ?: "没有读到目录"}"
                bannerDanger = true
            }
        }
    }

    LaunchedEffect(share.key, relativeDir) { reload() }

    fun send(source: UploadSource, overwrite: Boolean = false) {
        val dir = relativeDir
        busy = true
        banner = "正在上传 ${source.name}"
        bannerDanger = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { client.upload(share, dir, source, overwrite) { ensureActive() } }
            }
            busy = false
            result.onSuccess {
                when (it) {
                    UploadResult.ConfirmOverwrite -> {
                        pending = source
                        banner = "等待确认覆盖"
                    }
                    is UploadResult.Uploaded -> reload("已上传 ${source.name}，${it.bytes} 字节")
                }
            }.onFailure {
                bannerDanger = true
                banner = when (it) {
                    is SecurityException, is IOException -> "读取或传输失败，请检查文件授权和网络后重试。"
                    is IllegalStateException -> it.message ?: "上传失败"
                    else -> "上传失败，请检查网络和目录写入权限。"
                }
            }
        }
    }

    // OpenDocument grants temporary read access. Never persist the URI or derive a filesystem path.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            reading = true
            val resolver = context.contentResolver
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { resolver.document(uri) } }
                reading = false
                result.onSuccess {
                    selected = it
                    uploadName = it.name
                    uploadError = ""
                    showUpload = true
                }.onFailure {
                    banner = "无法读取文件信息，请检查文件权限后重新选择。"
                    bannerDanger = true
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TopBar(share.title, onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (relativeDir.isBlank()) "/" else "/$relativeDir",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f).testTag("file-path"),
            )
            if (relativeDir.isNotBlank()) {
                TextButton(
                    enabled = !busy && !reading,
                    onClick = {
                        relativeDir = relativeDir.substringBeforeLast('/', missingDelimiterValue = "")
                    },
                    modifier = Modifier.testTag("file-up"),
                ) { Text("上级") }
            }
            TextButton(
                onClick = {
                    selected = null
                    uploadName = ""
                    uploadBody = ""
                    uploadError = ""
                    showUpload = true
                },
                enabled = !busy && !reading && share.sftpReady,
                modifier = Modifier.testTag("open-upload"),
            ) { Text("新建文本") }
            TextButton(
                onClick = {
                    try {
                        picker.launch(arrayOf("*/*"))
                    } catch (_: ActivityNotFoundException) {
                        banner = "未找到系统文件选择器，请启用系统文件管理器。"
                        bannerDanger = true
                    } catch (_: SecurityException) {
                        banner = "系统不允许打开文件选择器。"
                        bannerDanger = true
                    }
                },
                enabled = !busy && !reading && share.sftpReady,
                modifier = Modifier.testTag("pick-document"),
            ) { Text("上传文件") }
        }
        Banner(if (reading) "正在读取文件信息" else banner, danger = !reading && bannerDanger)
        if (!share.sftpReady) {
            Text("这个共享盘还没配 SFTP，先到配置页补上。", color = Muted, fontSize = 14.sp)
        }
        entries.forEach { entry ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .then(
                        if (entry.directory) {
                            Modifier.clickable(enabled = !busy && !reading) {
                                relativeDir = listOf(relativeDir, entry.name)
                                    .filter { it.isNotBlank() }
                                    .joinToString("/")
                            }
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag(if (entry.directory) "dir-${entry.name}" else "file-${entry.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FileRowIcon(entry)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        color = Ink,
                        fontWeight = if (entry.directory) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Text(
                        if (entry.directory) "文件夹" else formatSize(entry.size),
                        color = Muted,
                        fontSize = 12.sp,
                    )
                }
                if (entry.directory) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "进入",
                        tint = Muted,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    TextButton(
                        onClick = {
                            val relativePath = listOf(relativeDir, entry.name)
                                .filter { it.isNotBlank() }
                                .joinToString("/")
                            val dest = File(context.filesDir, "downloads/$relativePath")
                            busy = true
                            banner = "正在下载 ${entry.name}"
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching { client.download(share, relativePath, dest) }
                                }
                                busy = false
                                result.onSuccess {
                                    banner = "已下载 ${entry.name}，${dest.length()} 字节"
                                    bannerDanger = false
                                }.onFailure {
                                    banner = "${it.javaClass.simpleName}: ${it.message ?: "下载失败"}"
                                    bannerDanger = true
                                }
                            }
                        },
                        enabled = !busy && !reading,
                        modifier = Modifier.testTag("download-${entry.name}"),
                    ) { Text("下载") }
                }
            }
        }
    }
    if (showUpload) {
        AlertDialog(
            onDismissRequest = { showUpload = false; selected = null },
            title = { Text(if (selected == null) "新建文本并上传" else "上传手机文件") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("上传到 ${share.title}/$relativeDir", color = Muted, fontSize = 12.sp)
                    if (uploadError.isNotBlank()) {
                        Text(uploadError, color = Red, fontSize = 13.sp, modifier = Modifier.testTag("upload-error"))
                    }
                    OutlinedTextField(
                        value = uploadName,
                        onValueChange = { uploadName = it },
                        modifier = Modifier.fillMaxWidth().testTag("upload-name"),
                        label = { Text("文件名") },
                        singleLine = true,
                    )
                    if (selected == null) OutlinedTextField(
                        value = uploadBody,
                        onValueChange = { uploadBody = it },
                        modifier = Modifier.fillMaxWidth().testTag("upload-body"),
                        label = { Text("内容") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = uploadName.trim()
                        if (!validUploadName(name)) {
                            uploadError = if (name.isEmpty()) "先填文件名。" else "文件名无效，请改名后再试。"
                            return@TextButton
                        }
                        val source = selected?.copy(name = name) ?: UploadSource.text(name, uploadBody)
                        showUpload = false
                        selected = null
                        send(source)
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("upload-file"),
                ) { Text("上传") }
            },
            dismissButton = {
                TextButton(onClick = { showUpload = false; selected = null }) { Text("取消") }
            },
        )
    }
    pending?.let { source ->
        val cancel = { pending = null; banner = "已取消上传" }
        AlertDialog(
            onDismissRequest = cancel,
            title = { Text("覆盖同名文件？") },
            text = { Text("${share.title}/$relativeDir 已有「${source.name}」，覆盖后无法撤销。") },
            confirmButton = {
                TextButton(onClick = { pending = null; send(source, overwrite = true) }) { Text("覆盖") }
            },
            dismissButton = { TextButton(onClick = cancel) { Text("取消") } },
        )
    }
}

@Composable
private fun PageColumn(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
private fun FormScaffold(
    title: String,
    onBack: () -> Unit,
    saveTag: String,
    onSave: () -> Unit,
    extra: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        TopBar(title, onBack)
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
            Spacer(Modifier.height(12.dp))
        }
        Button(
            onClick = onSave,
            modifier = Modifier.fillMaxWidth().testTag(saveTag),
        ) { Text("保存") }
        extra()
    }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack, modifier = Modifier.testTag("back")) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text("返回")
        }
        Spacer(Modifier.width(4.dp))
        Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FileRowIcon(entry: NasEntry) {
    val style = fileIconStyle(entry)
    Box(
        modifier = Modifier
            .size(42.dp)
            .background(style.background, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = if (entry.directory) "文件夹" else "文件",
            tint = style.tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

private data class FileIconStyle(
    val icon: ImageVector,
    val tint: Color,
    val background: Color,
)

private fun fileIconStyle(entry: NasEntry): FileIconStyle {
    if (entry.directory) {
        return FileIconStyle(Icons.Filled.Folder, Color(0xFFD97706), Color(0xFFFFF7ED))
    }
    val ext = entry.name.substringAfterLast('.', missingDelimiterValue = "").lowercase()
    return when (ext) {
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "heic" ->
            FileIconStyle(Icons.Filled.Image, Color(0xFF059669), Color(0xFFECFDF5))
        "mp4", "mkv", "avi", "mov", "webm" ->
            FileIconStyle(Icons.Filled.Movie, Color(0xFF7C3AED), Color(0xFFF5F3FF))
        "mp3", "wav", "flac", "aac", "m4a" ->
            FileIconStyle(Icons.Filled.AudioFile, Color(0xFFDB2777), Color(0xFFFDF2F8))
        "zip", "rar", "7z", "tar", "gz" ->
            FileIconStyle(Icons.Filled.Archive, Color(0xFFB45309), Color(0xFFFFFBEB))
        "pdf" ->
            FileIconStyle(Icons.Filled.PictureAsPdf, Color(0xFFDC2626), Color(0xFFFEF2F2))
        "txt", "md", "log", "rtf" ->
            FileIconStyle(Icons.Filled.Description, Color(0xFF2563EB), Color(0xFFEFF6FF))
        "xls", "xlsx", "csv" ->
            FileIconStyle(Icons.Filled.TableChart, Color(0xFF15803D), Color(0xFFF0FDF4))
        "apk" ->
            FileIconStyle(Icons.Filled.Android, Color(0xFF16A34A), Color(0xFFF0FDF4))
        "db", "sqlite", "sql" ->
            FileIconStyle(Icons.Filled.Storage, Color(0xFF0F766E), Color(0xFFF0FDFA))
        "json", "xml", "kt", "java", "js", "ts", "py", "sh", "ps1" ->
            FileIconStyle(Icons.Filled.Code, Color(0xFF4338CA), Color(0xFFEEF2FF))
        else ->
            FileIconStyle(Icons.AutoMirrored.Filled.InsertDriveFile, Color(0xFF475569), Color(0xFFF1F5F9))
    }
}

@Composable
private fun PowerStatusRow(status: PowerStatus, hint: String) {
    val (label, color) = when (status) {
        PowerStatus.On -> "已开机" to Green
        PowerStatus.Off -> "已关机" to Red
        PowerStatus.Checking -> "查询中…" to Muted
        PowerStatus.Unknown -> "状态未知" to Muted
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("power-status"),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(50)),
        )
        Spacer(Modifier.width(8.dp))
        Text(label, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (hint.isNotBlank() && hint != label && status == PowerStatus.Unknown) {
            Text(" · $hint", color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Line),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    tag: String,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
private fun Banner(text: String, danger: Boolean = false) {
    if (text.isBlank()) return
    Text(
        text,
        color = if (danger) Red else Muted,
        fontSize = 13.sp,
        modifier = Modifier.testTag("banner"),
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm-action")) { Text(confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun formatMac(hex: String): String {
    val normalized = normalizeMac(hex) ?: return hex
    return normalized.chunked(2).joinToString(":")
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024))
    else -> String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024))
}
