package com.example.netdatausage.data

import android.content.Context
import android.content.SharedPreferences
import com.example.netdatausage.engine.RunMode
import kotlinx.coroutines.flow.MutableStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

data class Prefs(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val defaultTargetGb: Double = 600.0,
    val defaultMode: RunMode = RunMode.ACTIVE,
    val passiveOnSec: Int = 60,
    val passiveOffSec: Int = 15,
    val threadsPerSource: Int = 8,
    val disabledSources: Set<String> = emptySet(),
    val customSources: Set<String> = emptySet(),
    val notifyTarget: Boolean = true,
    val notifyStopped: Boolean = true,
    val showSpeedChart: Boolean = true,
    val confirmStop: Boolean = false,
    val keepScreenOn: Boolean = false,
)

object Preferences {
    private const val NAME = "netdata_settings"
    private lateinit var store: SharedPreferences

    val state = MutableStateFlow(Prefs())

    fun init(context: Context) {
        if (::store.isInitialized) return
        store = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        state.value = load()
    }

    fun current(): Prefs = state.value

    fun update(block: (Prefs) -> Prefs) {
        val next = block(state.value)
        store.edit().apply {
            putString("theme", next.theme.name)
            putString("target_gb", next.defaultTargetGb.toString())
            putString("mode", next.defaultMode.name)
            putInt("passive_on", next.passiveOnSec)
            putInt("passive_off", next.passiveOffSec)
            putInt("threads", next.threadsPerSource)
            putString("disabled", next.disabledSources.joinToString(","))
            putString("custom", next.customSources.joinToString(","))
            putBoolean("notify_target", next.notifyTarget)
            putBoolean("notify_stopped", next.notifyStopped)
            putBoolean("show_chart", next.showSpeedChart)
            putBoolean("confirm_stop", next.confirmStop)
            putBoolean("keep_screen", next.keepScreenOn)
            apply()
        }
        state.value = next
    }

    private fun load(): Prefs = Prefs(
        theme = runCatching { ThemeMode.valueOf(store.getString("theme", "SYSTEM")!!) }
            .getOrDefault(ThemeMode.SYSTEM),
        defaultTargetGb = store.getString("target_gb", "600.0")?.toDoubleOrNull() ?: 600.0,
        defaultMode = runCatching { RunMode.valueOf(store.getString("mode", "ACTIVE")!!) }
            .getOrDefault(RunMode.ACTIVE),
        passiveOnSec = store.getInt("passive_on", 60),
        passiveOffSec = store.getInt("passive_off", 15),
        threadsPerSource = store.getInt("threads", 8),
        disabledSources = store.getString("disabled", "")!!.split(',').filter { it.isNotBlank() }.toSet(),
        customSources = store.getString("custom", "")!!.split(',').filter { it.isNotBlank() }.toSet(),
        notifyTarget = store.getBoolean("notify_target", true),
        notifyStopped = store.getBoolean("notify_stopped", true),
        showSpeedChart = store.getBoolean("show_chart", true),
        confirmStop = store.getBoolean("confirm_stop", false),
        keepScreenOn = store.getBoolean("keep_screen", false),
    )
}
