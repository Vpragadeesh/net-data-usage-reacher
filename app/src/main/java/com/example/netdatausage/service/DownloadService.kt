package com.example.netdatausage.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.annotation.RequiresApi
import com.example.netdatausage.SessionStore
import com.example.netdatausage.data.Preferences
import com.example.netdatausage.data.SessionRepository
import com.example.netdatausage.engine.DownloadEngine
import com.example.netdatausage.engine.RunMode
import com.example.netdatausage.engine.RunState
import com.example.netdatausage.engine.SessionSnapshot
import com.example.netdatausage.engine.SourceCatalog
import com.example.netdatausage.engine.StopReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DownloadService : Service() {
    companion object {
        const val ACTION_START = "com.example.netdatausage.START"
        const val ACTION_PAUSE = "com.example.netdatausage.PAUSE"
        const val ACTION_RESUME = "com.example.netdatausage.RESUME"
        const val ACTION_STOP = "com.example.netdatausage.STOP"
        const val EXTRA_TARGET_GB = "target_gb"
        const val EXTRA_MODE = "mode"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var repository: SessionRepository
    private var engine: DownloadEngine? = null
    private var tickerJob: Job? = null
    private var initDbJob: Job? = null
    private var gate: CellularGate? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var sessionId = -1L
    private var historyBaseBytes = 0L
    private var deviceStart = 0L
    private var finalized = false

    override fun onCreate() {
        super.onCreate()
        Preferences.init(applicationContext)
        repository = SessionRepository(this)
        Notifications.ensureChannel(this)
        observePreferenceChanges()
    }

    private fun observePreferenceChanges() {
        scope.launch {
            var lastTargetGb = Preferences.current().defaultTargetGb
            var lastMode = Preferences.current().defaultMode
            var lastOnSec = Preferences.current().passiveOnSec
            var lastOffSec = Preferences.current().passiveOffSec
            Preferences.state.collect { prefs ->
                if (prefs.defaultTargetGb == lastTargetGb &&
                    prefs.defaultMode == lastMode &&
                    prefs.passiveOnSec == lastOnSec &&
                    prefs.passiveOffSec == lastOffSec
                ) return@collect
                lastTargetGb = prefs.defaultTargetGb
                lastMode = prefs.defaultMode
                lastOnSec = prefs.passiveOnSec
                lastOffSec = prefs.passiveOffSec

                if (finalized) return@collect
                val newTargetBytes = (prefs.defaultTargetGb * 1024.0 * 1024.0 * 1024.0)
                    .toLong().coerceAtLeast(1L)
                val activeEngine = engine
                if (activeEngine != null && !activeEngine.isStopped()) {
                    activeEngine.updateTargetBytes(newTargetBytes)
                    activeEngine.updateMode(
                        prefs.defaultMode,
                        prefs.passiveOnSec * 1000L,
                        prefs.passiveOffSec * 1000L,
                    )
                    if (!activeEngine.isStopped()) {
                        refreshState()
                    }
                } else if (SessionStore.state.value.state == RunState.CHECKING) {
                    val updated = SessionStore.state.value.copy(
                        targetBytes = newTargetBytes,
                        mode = prefs.defaultMode,
                    )
                    SessionStore.state.value = updated
                    getSystemService(android.app.NotificationManager::class.java)
                        .notify(Notifications.NOTIFICATION_ID, Notifications.build(this@DownloadService, updated, historyBaseBytes))
                }
                val sid = sessionId
                if (sid > 0L) {
                    withContext(Dispatchers.IO) {
                        repository.updateConfig(sid, newTargetBytes, prefs.defaultMode)
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startSession(intent)
            ACTION_PAUSE -> {
                engine?.pause()
                refreshState()
            }
            ACTION_RESUME -> {
                engine?.resume()
                refreshState()
            }
            ACTION_STOP -> finalize(StopReason.USER)
        }
        return START_NOT_STICKY
    }

    private fun startSession(intent: Intent) {
        if (engine != null && !engine!!.isStopped()) return

        val prefs = Preferences.current()
        val targetGb = if (intent.hasExtra(EXTRA_TARGET_GB)) {
            intent.getDoubleExtra(EXTRA_TARGET_GB, prefs.defaultTargetGb)
        } else prefs.defaultTargetGb
        val mode = if (intent.hasExtra(EXTRA_MODE)) {
            runCatching { RunMode.valueOf(intent.getStringExtra(EXTRA_MODE) ?: "ACTIVE") }
                .getOrDefault(prefs.defaultMode)
        } else prefs.defaultMode
        val targetBytes = (targetGb * 1024.0 * 1024.0 * 1024.0).toLong().coerceAtLeast(1L)
        val sourceUrls = (SourceCatalog.DEFAULT_URLS + prefs.customSources)
            .filterNot { prefs.disabledSources.contains(it) }

        finalized = false
        SessionStore.speedHistory.value = emptyList()
        deviceStart = mobileBytes()
        initDbJob?.cancel()
        initDbJob = scope.launch(Dispatchers.IO) {
            val base = repository.totals().second
            val id = repository.begin(targetBytes, mode)
            withContext(Dispatchers.Main) {
                historyBaseBytes = base
                sessionId = id
                SessionStore.activeSessionId.value = id
                SessionStore.historyVersion.value++
                if (!finalized) {
                    getSystemService(android.app.NotificationManager::class.java)
                        .notify(
                            Notifications.NOTIFICATION_ID,
                            Notifications.build(this@DownloadService, SessionStore.state.value, historyBaseBytes),
                        )
                }
            }
        }

        val initial = SessionSnapshot(
            state = RunState.CHECKING,
            targetBytes = targetBytes,
            mode = mode,
            message = "Checking sources…",
        )
        SessionStore.state.value = initial
        startForegroundSafe(Notifications.build(this, initial, historyBaseBytes))
        acquireWakeLock()

        gate = CellularGate(this)
        gate!!.acquire(
            onReady = {
                scope.launch(Dispatchers.IO) {
                    val cached = SessionStore.validatedSources.value.filter { sourceUrls.contains(it.url) }
                    val fresh = System.currentTimeMillis() - SessionStore.lastSourceCheck.value < 10 * 60 * 1000L
                    val hasEnoughCached = cached.size >= 2 || (sourceUrls.size <= 1 && cached.isNotEmpty())
                    val sources = if (hasEnoughCached && fresh) cached else SourceCatalog.validate(sourceUrls)
                    withContext(Dispatchers.Main) {
                        if (finalized) return@withContext
                        val latestPrefs = Preferences.current()
                        val latestTargetBytes = (latestPrefs.defaultTargetGb * 1024.0 * 1024.0 * 1024.0)
                            .toLong().coerceAtLeast(1L)
                        SessionStore.validatedSources.value = sources
                        SessionStore.lastSourceCheck.value = System.currentTimeMillis()
                        SessionStore.sourceStatus.value = sourceUrls.map { url ->
                            com.example.netdatausage.engine.SourceStatus(
                                label = SourceCatalog.label(url),
                                state = when {
                                    sources.any { it.url == url } -> com.example.netdatausage.engine.SourceState.OK
                                    SourceCatalog.rateLimitedUrls.contains(url) -> com.example.netdatausage.engine.SourceState.RATE_LIMITED
                                    else -> com.example.netdatausage.engine.SourceState.OFFLINE
                                },
                                threads = 0,
                            )
                        }
                        if (sources.isEmpty()) {
                            finalize(StopReason.NO_SOURCES)
                        } else {
                            engine = DownloadEngine(
                                targetBytes = latestTargetBytes,
                                mode = latestPrefs.defaultMode,
                                sources = sources,
                                threadsPerSource = latestPrefs.threadsPerSource,
                                passiveOnMs = latestPrefs.passiveOnSec * 1000L,
                                passiveOffMs = latestPrefs.passiveOffSec * 1000L,
                            ).also { e ->
                                e.onStop = { reason -> finalize(reason) }
                            }
                            engine!!.start()
                            SessionStore.state.value = engine!!.snapshot()
                            startTicker()
                        }
                    }
                }
            },
            onFailure = { message ->
                SessionStore.state.value = SessionStore.state.value.copy(
                    state = RunState.ERROR,
                    stopReason = StopReason.ERROR,
                    message = message,
                )
                finalize(StopReason.ERROR)
            },
        )
    }

    private fun startForegroundSafe(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                Notifications.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            @Suppress("DEPRECATION")
            startForeground(Notifications.NOTIFICATION_ID, notification)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun refreshState() {
        val current = engine?.snapshot() ?: return
        val next = current.copy(deviceDeltaBytes = mobileDelta())
        SessionStore.state.value = next
        getSystemService(android.app.NotificationManager::class.java)
            .notify(Notifications.NOTIFICATION_ID, Notifications.build(this, next, historyBaseBytes))
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main) {
            var lastCheckpoint = 0L
            var lastChartSample = 0L
            while (isActive) {
                val e = engine ?: break
                val snapshot = e.snapshot().copy(deviceDeltaBytes = mobileDelta())
                SessionStore.state.value = snapshot
                val now = System.currentTimeMillis()
                if (now - lastChartSample >= 1000L) {
                    SessionStore.speedHistory.value =
                        (SessionStore.speedHistory.value + snapshot.speedBps).takeLast(40)
                    lastChartSample = now
                }
                getSystemService(android.app.NotificationManager::class.java)
                    .notify(Notifications.NOTIFICATION_ID, Notifications.build(this@DownloadService, snapshot, historyBaseBytes))

                if (now - lastCheckpoint >= 5000L && sessionId > 0L) {
                    val sid = sessionId
                    val tx = snapshot.transferredBytes
                    val delta = snapshot.deviceDeltaBytes
                    scope.launch(Dispatchers.IO) {
                        repository.checkpoint(sid, tx, delta)
                    }
                    lastCheckpoint = now
                }
                if (e.allSourcesOffline()) {
                    finalize(StopReason.NO_SOURCES)
                    break
                }
                delay(500L)
            }
        }
    }

    private fun finalize(reason: StopReason) {
        if (finalized) return
        finalized = true

        val currentEngine = engine
        engine = null
        val snapshot = (currentEngine?.snapshot() ?: SessionStore.state.value).copy(
            state = if (reason == StopReason.USER || reason == StopReason.TARGET) RunState.STOPPED else RunState.ERROR,
            stopReason = reason,
            deviceDeltaBytes = mobileDelta(),
        )
        SessionStore.state.value = snapshot
        tickerJob?.cancel()
        tickerJob = null
        releaseWakeLock()
        gate?.release()
        gate = null
        getSystemService(android.app.NotificationManager::class.java)
            .notify(Notifications.NOTIFICATION_ID, Notifications.build(this, snapshot, historyBaseBytes))
        stopForeground(STOP_FOREGROUND_REMOVE)

        val dbJob = initDbJob
        scope.launch(Dispatchers.IO) {
            currentEngine?.stop(reason)
            dbJob?.join()
            val sid = sessionId
            if (sid > 0L) {
                repository.finish(
                    sid,
                    snapshot.transferredBytes,
                    snapshot.deviceDeltaBytes,
                    reason,
                )
            }
            withContext(Dispatchers.Main) {
                SessionStore.activeSessionId.value = -1L
                SessionStore.historyVersion.value++
                stopSelf()
            }
        }
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "netdatausage:session")
        runCatching { wakeLock?.acquire() }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }
        wakeLock = null
    }

    private fun mobileBytes(): Long {
        val rx = TrafficStats.getMobileRxBytes()
        val tx = TrafficStats.getMobileTxBytes()
        return if (rx < 0 || tx < 0) 0L else rx + tx
    }

    private fun mobileDelta(): Long {
        val current = mobileBytes()
        if (current == 0L) return 0L
        if (current < deviceStart) {
            deviceStart = current
            return 0L
        }
        return current - deviceStart
    }

    override fun onDestroy() {
        if (!finalized) finalize(StopReason.USER)
        scope.cancel()
        super.onDestroy()
    }
}
