package com.example.netdatausage.engine

const val DEFAULT_TARGET_GB = 600L

enum class RunState { IDLE, CHECKING, RUNNING, PAUSED, STOPPED, ERROR }
enum class RunMode { ACTIVE, PASSIVE }
enum class StopReason { NONE, USER, TARGET, NO_SOURCES, ERROR }
enum class SourceState { PENDING, OK, OFFLINE, RATE_LIMITED }

data class SourceStatus(
    val label: String,
    val state: SourceState,
    val threads: Int,
)

data class SessionSnapshot(
    val state: RunState = RunState.IDLE,
    val transferredBytes: Long = 0L,
    val targetBytes: Long = DEFAULT_TARGET_GB * 1024L * 1024L * 1024L,
    val speedBps: Double = 0.0,
    val elapsedMs: Long = 0L,
    val etaMs: Long = -1L,
    val mode: RunMode = RunMode.ACTIVE,
    val stopReason: StopReason = StopReason.NONE,
    val deviceDeltaBytes: Long = 0L,
    val sources: List<SourceStatus> = emptyList(),
    val message: String = "",
)

data class SessionSummary(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long?,
    val targetBytes: Long,
    val transferredBytes: Long,
    val mode: RunMode,
    val stopReason: StopReason,
    val deviceDeltaBytes: Long,
)
