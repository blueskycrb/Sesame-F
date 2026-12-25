package io.github.daqinshihuang.sesame.update

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import io.github.daqinshihuang.sesame.BuildConfig
import io.github.daqinshihuang.sesame.ui.settings.UpdateCheckPolicy
import io.github.daqinshihuang.sesame.util.Log
import java.io.File

enum class UpdatePhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    READY,
    INSTALL_LAUNCHED,
    ERROR_CHECK,
    ERROR_DOWNLOAD
}

data class UpdateState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val info: UpdateInfo? = null,
    val downloaded: Long = 0L,
    val total: Long = 0L,
    val apkPath: String? = null,
    val message: String? = null,
    val ignoredVersion: String? = null
)

/** 最近一次检查的结果，用于在关于页区分「没新版」与「没查成」 */
data class UpdateCheckRecord(
    val atMillis: Long,
    val message: String,
    val failed: Boolean
)

/**
 * 应用内更新状态机。
 *
 * 只通过 Compose state 暴露状态，所有状态变更都 post 到主线程；Activity 只需挂一个 UpdateDialogHost 和少量入口调用，
 * 逻辑全部集中在 update 包内，方便后续与主分支变化合并。
 */
object AppUpdateManager {

    val state = mutableStateOf(UpdateState())
    val dialogVisible = mutableStateOf(false)

    /** 最近一次检查（含自动检查）的结果与时间，关于页据此显示「上次检查」 */
    val lastCheck = mutableStateOf<UpdateCheckRecord?>(null)

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var checkInFlight = false

    /** 检查代际号：切换渠道时递增，在途的旧渠道结果据此丢弃 */
    @Volatile
    private var checkGeneration = 0L

    @Volatile
    private var manualRequested = false

    @Volatile
    private var downloading = false

    @Volatile
    private var downloadHandle: UpdateDownloadHandle? = null

    /** 上一次自动检查的时刻（elapsedRealtime），用于回前台时按间隔节流 */
    @Volatile
    private var lastAutoCheckAt = 0L

    /** 回到前台补检查的最小间隔：低于这个值不重复请求 GitHub */
    private const val AUTO_CHECK_INTERVAL_MS = 30L * 60 * 1000

    /** 关于页展示前把落盘的上次检查结果读回内存状态（进程重启后仍能看到） */
    fun loadLastCheck(context: Context) {
        if (lastCheck.value != null) return
        val prefs = UpdatePreferences(context.applicationContext)
        val at = prefs.lastCheckAt
        if (at > 0L) {
            lastCheck.value = UpdateCheckRecord(at, prefs.lastCheckMessage ?: "", prefs.lastCheckFailed)
        }
    }

    fun isAutoCheckEnabled(context: Context): Boolean =
        UpdatePreferences(context).autoCheckEnabled

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        UpdatePreferences(context).autoCheckEnabled = enabled
    }

    fun getUpdateChannel(context: Context): UpdateChannel {
        val stored = UpdatePreferences(context).updateChannel
        return UpdateChannel.entries.firstOrNull { it.storageValue == stored } ?: UpdateChannel.STABLE
    }

    fun setUpdateChannel(context: Context, channel: UpdateChannel) {
        val prefs = UpdatePreferences(context)
        val oldChannel = prefs.updateChannel
        prefs.updateChannel = channel.storageValue
        if (UpdateCheckPolicy.shouldResetIgnored(oldChannel, channel.storageValue)) {
            // 旧渠道的忽略记录不适用于新渠道，否则同版本号可能在新渠道被永久忽略
            prefs.ignoredVersion = null
        }
        // 新渠道允许立即重新检查，不受上次自动检查的 30 分钟节流限制
        lastAutoCheckAt = 0L
        checkGeneration++
        synchronized(this) {
            checkInFlight = false
            manualRequested = false
        }
        mainHandler.post {
            val phase = state.value.phase
            if (UpdateCheckPolicy.canClearStateOnChannelChange(phase.name)) {
                state.value = UpdateState()
            }
        }
    }

    /** 启动时静默检查：每次启动检查一次（与原版一致），有新版且未被忽略时回调（主线程）。 */
    fun checkOnLaunch(context: Context, onUpdateFound: () -> Unit) {
        val app = context.applicationContext
        val prefs = UpdatePreferences(app)
        if (!prefs.autoCheckEnabled) return
        lastAutoCheckAt = SystemClock.elapsedRealtime()
        startCheck(app, manual = false, onUpdateFound = onUpdateFound)
    }

    /**
     * 回到前台时补一次静默检查（主线程）。
     *
     * 进程被系统缓存后再进入只走 onResume，不会重建 Activity；只在 onCreate 检查的话，这类设备永远看不到新版提示。
     * 这里按 [AUTO_CHECK_INTERVAL_MS] 节流，并跳过已经弹出横幅或正在下载的状态，避免打扰。
     */
    fun maybeCheckOnResume(context: Context, onUpdateFound: () -> Unit) {
        val app = context.applicationContext
        if (!UpdatePreferences(app).autoCheckEnabled) return
        if (checkInFlight) return
        when (state.value.phase) {
            UpdatePhase.AVAILABLE,
            UpdatePhase.DOWNLOADING,
            UpdatePhase.VERIFYING,
            UpdatePhase.READY,
            UpdatePhase.INSTALL_LAUNCHED,
            UpdatePhase.ERROR_DOWNLOAD -> return
            else -> Unit
        }
        val now = SystemClock.elapsedRealtime()
        if (lastAutoCheckAt != 0L && now - lastAutoCheckAt < AUTO_CHECK_INTERVAL_MS) return
        lastAutoCheckAt = now
        startCheck(app, manual = false, onUpdateFound = onUpdateFound)
    }

    /** 用户点击「有新版」或关于页「检查更新」；recheck=true 时即使已有 AVAILABLE 也重新检查 */
    fun openDialog(context: Context, recheck: Boolean = false) {
        val app = context.applicationContext
        dialogVisible.value = true
        val s = state.value
        if (!UpdateCheckPolicy.shouldReuseStateOnOpen(s.phase.name, recheck)) {
            startCheck(app, manual = true, onUpdateFound = null)
        }
    }

    fun retryCheck(context: Context) {
        startCheck(context.applicationContext, manual = true, onUpdateFound = null)
    }

    fun dismissDialog() {
        val s = state.value
        if (s.phase == UpdatePhase.INSTALL_LAUNCHED) {
            state.value = s.copy(phase = UpdatePhase.READY)
        }
        dialogVisible.value = false
    }

    fun ignoreCurrentVersion(context: Context) {
        val info = state.value.info ?: return
        UpdatePreferences(context).ignoredVersion = info.version
        dialogVisible.value = false
        state.value = UpdateState(phase = UpdatePhase.IDLE, ignoredVersion = info.version)
    }

    fun startDownload(context: Context) {
        val info = state.value.info ?: return
        synchronized(this) {
            if (downloading) return
            downloading = true
        }
        val app = context.applicationContext
        val prefs = UpdatePreferences(app)
        val handle = UpdateDownloadHandle()
        downloadHandle = handle
        val ignoredVersion = state.value.ignoredVersion
        state.value = UpdateState(
            phase = UpdatePhase.DOWNLOADING,
            info = info,
            downloaded = 0L,
            total = info.apkSize,
            ignoredVersion = ignoredVersion
        )
        Thread({
            var downloadedFile: File? = null
            try {
                val file = UpdateDownloader.download(
                    context = app,
                    info = info,
                    preferredSource = prefs.lastSource,
                    handle = handle,
                    onProgress = { downloaded, total ->
                        mainHandler.post {
                            if (downloadHandle === handle && state.value.phase == UpdatePhase.DOWNLOADING) {
                                val s = state.value
                                state.value = s.copy(
                                    downloaded = downloaded,
                                    total = if (total > 0L) total else s.total
                                )
                            }
                        }
                    },
                    onVerifying = {
                        mainHandler.post {
                            if (downloadHandle === handle) {
                                val s = state.value
                                state.value = s.copy(
                                    phase = UpdatePhase.VERIFYING,
                                    downloaded = s.total.coerceAtLeast(s.downloaded),
                                    total = s.total.coerceAtLeast(s.downloaded)
                                )
                            }
                        }
                    },
                    onSourceSucceeded = { prefs.lastSource = it }
                )
                downloadedFile = file
                UpdateVerifier.verifyDownloadedApk(app, file, info)
                mainHandler.post {
                    if (downloadHandle === handle) {
                        downloading = false
                        downloadHandle = null
                        val size = file.length()
                        state.value = UpdateState(
                            phase = UpdatePhase.READY,
                            info = info,
                            downloaded = size,
                            total = size,
                            apkPath = file.absolutePath,
                            ignoredVersion = ignoredVersion
                        )
                    }
                }
            } catch (_: DownloadCancelledException) {
                mainHandler.post {
                    if (downloadHandle === handle) {
                        downloading = false
                        downloadHandle = null
                        state.value = UpdateState(
                            phase = UpdatePhase.AVAILABLE,
                            info = info,
                            ignoredVersion = ignoredVersion
                        )
                    }
                }
            } catch (t: Throwable) {
                Log.error("AppUpdate", "下载或校验安装包失败: ${t.message}")
                downloadedFile?.delete()
                mainHandler.post {
                    if (downloadHandle === handle) {
                        downloading = false
                        downloadHandle = null
                        state.value = UpdateState(
                            phase = UpdatePhase.ERROR_DOWNLOAD,
                            info = info,
                            message = t.message ?: "下载失败",
                            ignoredVersion = ignoredVersion
                        )
                    }
                }
            }
        }, "app-update-download").start()
    }

    fun cancelDownload() {
        val handle = downloadHandle
        if (handle != null) {
            handle.cancel()
        } else if (state.value.phase == UpdatePhase.DOWNLOADING) {
            state.value = state.value.copy(phase = UpdatePhase.AVAILABLE)
        }
    }

    /** 交给系统安装器；返回结果供界面提示（未授权时会自动跳到授权页）。 */
    fun install(activity: Activity): UpdateInstaller.Result {
        val s = state.value
        val path = s.apkPath
        if (s.phase != UpdatePhase.READY || path.isNullOrBlank()) {
            return UpdateInstaller.Result.Failed("安装包尚未准备好，请先下载")
        }
        val result = UpdateInstaller.install(activity, File(path))
        when (result) {
            is UpdateInstaller.Result.Started -> {
                state.value = s.copy(phase = UpdatePhase.INSTALL_LAUNCHED)
            }
            is UpdateInstaller.Result.NeedsPermission -> {
                UpdateInstaller.openInstallPermissionSettings(activity)
            }
            is UpdateInstaller.Result.Failed -> {
                // 保持 READY，用户可重试
            }
        }
        return result
    }

    private fun startCheck(app: Context, manual: Boolean, onUpdateFound: (() -> Unit)?) {
        synchronized(this) {
            if (checkInFlight) {
                if (manual) {
                    manualRequested = true
                    mainHandler.post {
                        val phase = state.value.phase
                        if (phase != UpdatePhase.DOWNLOADING &&
                            phase != UpdatePhase.VERIFYING &&
                            phase != UpdatePhase.READY
                        ) {
                            state.value = UpdateState(phase = UpdatePhase.CHECKING)
                        }
                    }
                }
                return
            }
            checkInFlight = true
            manualRequested = manual
        }
        val prefs = UpdatePreferences(app)
        if (manual) {
            state.value = UpdateState(phase = UpdatePhase.CHECKING)
        }
        val startedGeneration = checkGeneration
        Thread({
            val result = try {
                val includePrerelease = prefs.updateChannel == UpdateChannel.BETA.storageValue
                UpdateChecker.check(
                    BuildConfig.VERSION_NAME,
                    prefs.lastSource,
                    includePrerelease
                )
            } catch (t: Throwable) {
                UpdateCheckResult.Failed("检查更新失败：${t.message ?: "未知错误"}")
            }
            val isManual = manualRequested
            val ignoredVersion = prefs.ignoredVersion
            mainHandler.post {
                val stale = synchronized(this) {
                    if (UpdateCheckPolicy.isStale(startedGeneration, checkGeneration)) {
                        true
                    } else {
                        checkInFlight = false
                        manualRequested = false
                        false
                    }
                }
                // 在途期间切换过渠道：旧渠道结果直接丢弃，不能覆盖新渠道状态
                if (stale) return@post
                val now = System.currentTimeMillis()
                val record = when (result) {
                    is UpdateCheckResult.Found -> UpdateCheckRecord(now, "发现 v${result.info.version}", false)
                    UpdateCheckResult.UpToDate -> UpdateCheckRecord(now, "已是最新版本", false)
                    is UpdateCheckResult.Failed -> UpdateCheckRecord(now, result.message, true)
                }
                lastCheck.value = record
                UpdatePreferences(app).apply {
                    lastCheckAt = now
                    lastCheckMessage = record.message
                    lastCheckFailed = record.failed
                }
                when (result) {
                    is UpdateCheckResult.Found -> {
                        val ignored = result.info.version == ignoredVersion
                        if (isManual) {
                            state.value = UpdateState(
                                phase = UpdatePhase.AVAILABLE,
                                info = result.info,
                                ignoredVersion = ignoredVersion
                            )
                            onUpdateFound?.invoke()
                        } else if (!ignored) {
                            state.value = UpdateState(
                                phase = UpdatePhase.AVAILABLE,
                                info = result.info,
                                ignoredVersion = ignoredVersion
                            )
                            onUpdateFound?.invoke()
                        }
                    }
                    UpdateCheckResult.UpToDate -> {
                        if (isManual) {
                            state.value = UpdateState(
                                phase = UpdatePhase.UP_TO_DATE,
                                ignoredVersion = ignoredVersion
                            )
                        }
                    }
                    is UpdateCheckResult.Failed -> {
                        if (isManual) {
                            state.value = UpdateState(
                                phase = UpdatePhase.ERROR_CHECK,
                                message = result.message,
                                ignoredVersion = ignoredVersion
                            )
                        }
                    }
                }
            }
        }, "app-update-check").start()
    }
}
