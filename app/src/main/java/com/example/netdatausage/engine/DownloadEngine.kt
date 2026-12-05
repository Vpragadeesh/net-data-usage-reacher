package com.example.netdatausage.engine

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

class DownloadEngine(
    @Volatile private var targetBytes: Long,
    @Volatile private var mode: RunMode,
    private val sources: List<ValidatedSource>,
    private val threadsPerSource: Int = 4,
    @Volatile private var passiveOnMs: Long = 60_000L,
    @Volatile private var passiveOffMs: Long = 15_000L,
) {
    private val transferred = AtomicLong(0L)
    private val failures = ConcurrentHashMap<String, Int>()
    private val offline: MutableSet<String> =
        Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val connections = ConcurrentHashMap<Int, HttpURLConnection>()
    private val threads = CopyOnWriteArrayList<Thread>()

    private val startedAt = System.currentTimeMillis()
    private val speedSamples = ArrayDeque<Pair<Long, Long>>()
    private var lastSpeedUpdate = 0L
    private var smoothedSpeed = 0.0
    private var displayedSpeed = 0.0
    private var wasPaused = false

    @Volatile private var paused = false
    @Volatile private var passivePaused = false
    @Volatile private var passiveStarted = false
    @Volatile private var stopped = false
    @Volatile private var sessionStopReason = StopReason.NONE

    var onStop: (StopReason) -> Unit = {}
    var onStatusChanged: () -> Unit = {}

    fun start() {
        if (sources.isEmpty()) {
            stop(StopReason.NO_SOURCES)
            return
        }
        sources.forEachIndexed { sourceIndex, source ->
            repeat(threadsPerSource) { part ->
                val thread = Thread({ worker(source, part) }, "burn-${sourceIndex}-${part}")
                thread.isDaemon = true
                threads.add(thread)
                thread.start()
            }
        }
        if (mode == RunMode.PASSIVE) {
            startPassiveController()
        }
    }

    private fun startPassiveController() {
        if (passiveStarted || stopped) return
        passiveStarted = true
        val controller = Thread({
            while (!stopped) {
                try {
                    if (mode != RunMode.PASSIVE) {
                        passivePaused = false
                        Thread.sleep(500)
                        continue
                    }
                    Thread.sleep(passiveOnMs)
                    if (stopped || mode != RunMode.PASSIVE) continue
                    passivePaused = true
                    Thread.sleep(passiveOffMs)
                    passivePaused = false
                } catch (_: InterruptedException) {
                    break
                }
            }
        }, "passive-cycle")
        controller.isDaemon = true
        threads.add(controller)
        controller.start()
    }

    fun updateTargetBytes(newTargetBytes: Long) {
        targetBytes = newTargetBytes.coerceAtLeast(1L)
        if (!stopped && transferred.get() >= targetBytes) {
            stop(StopReason.TARGET)
        }
    }

    fun updateMode(newMode: RunMode, newPassiveOnMs: Long, newPassiveOffMs: Long) {
        passiveOnMs = newPassiveOnMs.coerceAtLeast(1_000L)
        passiveOffMs = newPassiveOffMs.coerceAtLeast(1_000L)
        mode = newMode
        if (newMode == RunMode.ACTIVE) {
            passivePaused = false
        } else {
            startPassiveController()
        }
    }

    fun pause() { paused = true }

    fun resume() { paused = false }

    fun isPaused(): Boolean = paused || passivePaused

    fun isStopped(): Boolean = stopped

    fun allSourcesOffline(): Boolean =
        sources.isNotEmpty() && sources.all { offline.contains(it.url) }

    fun stop(reason: StopReason) {
        if (stopped) return
        stopped = true
        sessionStopReason = reason
        connections.values.forEach { runCatching { it.disconnect() } }
        connections.clear()
        threads.forEach { runCatching { it.interrupt() } }
        onStop(reason)
    }

    fun join(timeoutMs: Long) {
        threads.forEach { runCatching { it.join(timeoutMs) } }
    }

    @Synchronized
    fun snapshot(): SessionSnapshot {
        val now = System.currentTimeMillis()
        val bytes = transferred.get()
        val currentlyPaused = stopped || isPaused()

        if (currentlyPaused) {
            speedSamples.clear()
            smoothedSpeed = 0.0
            displayedSpeed = 0.0
            wasPaused = true
        } else {
            if (wasPaused) {
                speedSamples.clear()
                wasPaused = false
            }
            speedSamples.addLast(now to bytes)
            while (speedSamples.size > 2 && now - speedSamples.first().first > 3_000L) {
                speedSamples.removeFirst()
            }
            val oldest = speedSamples.first()
            val windowMs = (now - oldest.first).coerceAtLeast(1L)
            val windowSpeed = ((bytes - oldest.second).coerceAtLeast(0L) * 1000.0) / windowMs
            smoothedSpeed = if (smoothedSpeed == 0.0) {
                windowSpeed
            } else {
                0.25 * windowSpeed + 0.75 * smoothedSpeed
            }
            if (displayedSpeed == 0.0 || now - lastSpeedUpdate >= 1_000L) {
                displayedSpeed = smoothedSpeed
                lastSpeedUpdate = now
            }
        }
        val speed = displayedSpeed
        val remaining = (targetBytes - bytes).coerceAtLeast(0L)
        val eta = if (speed > 0.0) ((remaining / speed) * 1000.0).toLong() else -1L

        val statuses = sources.map { source ->
            SourceStatus(
                label = source.label,
                state = if (offline.contains(source.url)) SourceState.OFFLINE else SourceState.OK,
                threads = if (offline.contains(source.url)) 0 else threadsPerSource,
            )
        }

        return SessionSnapshot(
            state = when {
                stopped -> if (sessionStopReason == StopReason.USER || sessionStopReason == StopReason.TARGET) RunState.STOPPED else RunState.ERROR
                isPaused() -> RunState.PAUSED
                else -> RunState.RUNNING
            },
            transferredBytes = bytes,
            targetBytes = targetBytes,
            speedBps = speed,
            elapsedMs = (now - startedAt).coerceAtLeast(0L),
            etaMs = eta,
            mode = mode,
            stopReason = sessionStopReason,
            sources = statuses,
            message = when (sessionStopReason) {
                StopReason.NO_SOURCES -> "No download sources are reachable."
                StopReason.ERROR -> "Session stopped after an error."
                else -> ""
            },
        )
    }

    private fun worker(source: ValidatedSource, part: Int) {
        val buffer = ByteArray(64 * 1024)
        var attempt = 0
        val workerKey = System.identityHashCode(Thread.currentThread())

        while (!stopped) {
            if (offline.contains(source.url)) {
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    break
                }
                continue
            }
            while ((paused || passivePaused) && !stopped) {
                try {
                    Thread.sleep(100)
                } catch (_: InterruptedException) {
                    break
                }
            }
            if (stopped) break

            var connection: HttpURLConnection? = null
            try {
                connection = URL(source.url).openConnection() as HttpURLConnection
                connections[workerKey] = connection
                connection.connectTimeout = 5_000
                connection.readTimeout = 10_000
                connection.instanceFollowRedirects = true
                SourceCatalog.applyHeaders(connection, source.url)
                // Only Range-split large (>256 MB) files so smaller streams stay open for
                // their full length and avoid constant TCP slow-start resets.
                val length = source.length
                if (length != null && length > 256L * 1024L * 1024L && threadsPerSource > 1) {
                    val partSize = length / threadsPerSource
                    val start = part.toLong() * partSize
                    val end = if (part == threadsPerSource - 1) length - 1 else start + partSize - 1
                    connection.setRequestProperty("Range", "bytes=$start-$end")
                }
                connection.connect()
                val code = connection.responseCode
                if (code !in 200..299) throw IOException("HTTP $code")

                connection.inputStream.use { input ->
                    while (!stopped) {
                        while ((paused || passivePaused) && !stopped) {
                            Thread.sleep(100)
                        }
                        if (stopped) break
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        attempt = 0
                        failures[source.url] = 0
                        val total = transferred.addAndGet(read.toLong())
                        if (total >= targetBytes) {
                            stop(StopReason.TARGET)
                            return
                        }
                    }
                }
            } catch (_: InterruptedException) {
                break
            } catch (_: Exception) {
                if (stopped) break
                attempt++
                val count = (failures[source.url] ?: 0) + 1
                failures[source.url] = count
                if (count >= 3) {
                    offline.add(source.url)
                    onStatusChanged()
                }
                try {
                    Thread.sleep(Formatters.backoffDelayMs(attempt))
                } catch (_: InterruptedException) {
                    break
                }
            } finally {
                connections.remove(workerKey)
                runCatching { connection?.disconnect() }
            }
        }
    }
}
