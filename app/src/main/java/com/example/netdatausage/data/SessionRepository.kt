package com.example.netdatausage.data

import android.content.ContentValues
import android.content.Context
import com.example.netdatausage.engine.RunMode
import com.example.netdatausage.engine.SessionSummary
import com.example.netdatausage.engine.StopReason

class SessionRepository(context: Context) {
    private val helper = SessionDbHelper(context)

    fun begin(targetBytes: Long, mode: RunMode, startedAt: Long = System.currentTimeMillis()): Long {
        val values = ContentValues().apply {
            put("started_at", startedAt)
            put("target_bytes", targetBytes)
            put("transferred_bytes", 0L)
            put("mode", mode.name)
            put("stop_reason", StopReason.NONE.name)
            put("device_delta", 0L)
        }
        return helper.writableDatabase.insert("sessions", null, values)
    }

    fun checkpoint(id: Long, transferredBytes: Long, deviceDeltaBytes: Long) {
        if (id <= 0L) return
        val values = ContentValues().apply {
            put("transferred_bytes", transferredBytes)
            put("device_delta", deviceDeltaBytes)
        }
        helper.writableDatabase.update("sessions", values, "_id = ?", arrayOf(id.toString()))
    }

    fun updateConfig(id: Long, targetBytes: Long, mode: RunMode) {
        if (id <= 0L) return
        val values = ContentValues().apply {
            put("target_bytes", targetBytes)
            put("mode", mode.name)
        }
        helper.writableDatabase.update("sessions", values, "_id = ?", arrayOf(id.toString()))
    }

    fun finish(
        id: Long,
        transferredBytes: Long,
        deviceDeltaBytes: Long,
        stopReason: StopReason,
        endedAt: Long = System.currentTimeMillis(),
    ) {
        if (id <= 0L) return
        val values = ContentValues().apply {
            put("transferred_bytes", transferredBytes)
            put("device_delta", deviceDeltaBytes)
            put("stop_reason", stopReason.name)
            put("ended_at", endedAt)
        }
        helper.writableDatabase.update("sessions", values, "_id = ?", arrayOf(id.toString()))
    }

    fun all(): List<SessionSummary> {
        val result = mutableListOf<SessionSummary>()
        val cursor = helper.readableDatabase.query(
            "sessions", null, null, null, null, null, "started_at DESC"
        )
        cursor.use {
            val idIndex = it.getColumnIndexOrThrow("_id")
            val startedIndex = it.getColumnIndexOrThrow("started_at")
            val endedIndex = it.getColumnIndexOrThrow("ended_at")
            val targetIndex = it.getColumnIndexOrThrow("target_bytes")
            val transferredIndex = it.getColumnIndexOrThrow("transferred_bytes")
            val modeIndex = it.getColumnIndexOrThrow("mode")
            val reasonIndex = it.getColumnIndexOrThrow("stop_reason")
            val deltaIndex = it.getColumnIndexOrThrow("device_delta")
            while (it.moveToNext()) {
                result.add(
                    SessionSummary(
                        id = it.getLong(idIndex),
                        startedAt = it.getLong(startedIndex),
                        endedAt = if (it.isNull(endedIndex)) null else it.getLong(endedIndex),
                        targetBytes = it.getLong(targetIndex),
                        transferredBytes = it.getLong(transferredIndex),
                        mode = runCatching { RunMode.valueOf(it.getString(modeIndex)) }
                            .getOrDefault(RunMode.ACTIVE),
                        stopReason = runCatching { StopReason.valueOf(it.getString(reasonIndex)) }
                            .getOrDefault(StopReason.NONE),
                        deviceDeltaBytes = it.getLong(deltaIndex),
                    )
                )
            }
        }
        return result
    }

    fun delete(id: Long) {
        if (id <= 0L) return
        helper.writableDatabase.delete("sessions", "_id = ?", arrayOf(id.toString()))
    }

    fun clearAll() {
        helper.writableDatabase.delete("sessions", null, null)
    }

    fun totals(): Pair<Int, Long> = totalsExcluding(-1L)

    fun totalsExcluding(excludeId: Long): Pair<Int, Long> {
        val cursor = if (excludeId > 0L) {
            helper.readableDatabase.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(transferred_bytes), 0) FROM sessions WHERE _id != ?",
                arrayOf(excludeId.toString()),
            )
        } else {
            helper.readableDatabase.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(transferred_bytes), 0) FROM sessions", null
            )
        }
        cursor.use {
            if (it.moveToFirst()) return it.getInt(0) to it.getLong(1)
        }
        return 0 to 0L
    }
}
