package com.example.netdatausage.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.netdatausage.SessionStore
import com.example.netdatausage.data.Preferences
import com.example.netdatausage.data.SessionRepository
import com.example.netdatausage.data.ThemeMode
import com.example.netdatausage.engine.RunMode
import com.example.netdatausage.engine.SessionSnapshot
import com.example.netdatausage.engine.SourceCatalog
import com.example.netdatausage.engine.SourceHealth
import com.example.netdatausage.engine.SourceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(padding: PaddingValues) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs by Preferences.state.collectAsState()
    val sourceStatus by SessionStore.sourceStatus.collectAsState()
    val sourceChecking by SessionStore.sourceChecking.collectAsState()
    val lastSourceCheck by SessionStore.lastSourceCheck.collectAsState()
    val repository = remember { SessionRepository(context.applicationContext) }
    var confirmClear by remember { mutableStateOf(false) }
    var historyNotice by remember { mutableStateOf("") }
    var ignoringBattery by remember {
        mutableStateOf(
            context.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) == true,
        )
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ignoringBattery = context.getSystemService(PowerManager::class.java)
                    ?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var targetInput by remember {
        mutableStateOf(
            if (prefs.defaultTargetGb % 1.0 == 0.0) {
                prefs.defaultTargetGb.toLong().toString()
            } else {
                prefs.defaultTargetGb.toString()
            },
        )
    }
    var passiveOnInput by remember { mutableStateOf(prefs.passiveOnSec.toString()) }
    var passiveOffInput by remember { mutableStateOf(prefs.passiveOffSec.toString()) }
    var newSource by remember { mutableStateOf("") }
    var sourceError by remember { mutableStateOf("") }

    LaunchedEffect(prefs.defaultTargetGb) {
        val currentParsed = targetInput.toDoubleOrNull()
        if (currentParsed != prefs.defaultTargetGb && targetInput.isNotEmpty()) {
            targetInput = if (prefs.defaultTargetGb % 1.0 == 0.0) {
                prefs.defaultTargetGb.toLong().toString()
            } else {
                prefs.defaultTargetGb.toString()
            }
        }
    }

    LaunchedEffect(prefs.passiveOnSec) {
        if (passiveOnInput.toIntOrNull() != prefs.passiveOnSec && passiveOnInput.isNotEmpty()) {
            passiveOnInput = prefs.passiveOnSec.toString()
        }
    }

    LaunchedEffect(prefs.passiveOffSec) {
        if (passiveOffInput.toIntOrNull() != prefs.passiveOffSec && passiveOffInput.isNotEmpty()) {
            passiveOffInput = prefs.passiveOffSec.toString()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val rows = repository.all()
            val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.bufferedWriter().use { writer ->
                    writer.write("started,ended,target_bytes,transferred_bytes,mode,stop_reason,device_delta\n")
                    rows.forEach { row ->
                        val started = formatter.format(Date(row.startedAt))
                        val ended = row.endedAt?.let { formatter.format(Date(it)) } ?: ""
                        writer.write(
                            listOf(
                                started, ended, row.targetBytes, row.transferredBytes,
                                row.mode.name, row.stopReason.name, row.deviceDeltaBytes,
                            ).joinToString(",") + "\n",
                        )
                    }
                }
            }
            withContext(Dispatchers.Main) {
                historyNotice = "Exported ${rows.size} session(s) to CSV."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SettingsSection("APPEARANCE") {
            SettingBlock("Theme") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    ChoiceButton("System", prefs.theme == ThemeMode.SYSTEM, Modifier.weight(1f)) {
                        Preferences.update { it.copy(theme = ThemeMode.SYSTEM) }
                    }
                    ChoiceButton("Light", prefs.theme == ThemeMode.LIGHT, Modifier.weight(1f)) {
                        Preferences.update { it.copy(theme = ThemeMode.LIGHT) }
                    }
                    ChoiceButton("Dark", prefs.theme == ThemeMode.DARK, Modifier.weight(1f)) {
                        Preferences.update { it.copy(theme = ThemeMode.DARK) }
                    }
                    ChoiceButton("AMOLED", prefs.theme == ThemeMode.AMOLED, Modifier.weight(1f)) {
                        Preferences.update { it.copy(theme = ThemeMode.AMOLED) }
                    }
                }
            }
        }

        SettingsSection("SESSION DEFAULTS") {
            val targetParsed = targetInput.toDoubleOrNull()
            val targetValid = targetParsed != null && targetParsed > 0.0
            val targetFocusRequester = remember { FocusRequester() }
            val focusManager = LocalFocusManager.current
            var targetNotice by remember { mutableStateOf("") }

            fun applyTarget() {
                val gb = targetInput.toDoubleOrNull()
                if (gb != null && gb > 0.0) {
                    Preferences.update { it.copy(defaultTargetGb = gb) }
                    focusManager.clearFocus()
                    val formatted = if (gb % 1.0 == 0.0) gb.toLong().toString() else gb.toString()
                    targetNotice = "Target set to $formatted GB"
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() || it == '.' }
                        targetInput = filtered
                        targetNotice = ""
                        filtered.toDoubleOrNull()?.let { gb ->
                            if (gb > 0.0) Preferences.update { it.copy(defaultTargetGb = gb) }
                        }
                    },
                    label = { Text("Default target (GB)") },
                    isError = !targetValid,
                    supportingText = when {
                        !targetValid -> ({ Text("Enter a positive number in GB") })
                        targetNotice.isNotEmpty() -> ({ Text(targetNotice, color = MaterialTheme.colorScheme.primary) })
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { applyTarget() }),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(targetFocusRequester),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Button(
                        onClick = {
                            targetInput = ""
                            targetNotice = ""
                            targetFocusRequester.requestFocus()
                        },
                        enabled = targetInput.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = Spacing.md),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.weight(1f).height(Spacing.xxl),
                    ) { Text("CLEAR", maxLines = 1, softWrap = false) }
                    Button(
                        onClick = { applyTarget() },
                        enabled = targetValid,
                        contentPadding = PaddingValues(horizontal = Spacing.md),
                        modifier = Modifier.weight(1f).height(Spacing.xxl),
                    ) { Text("OK", maxLines = 1, softWrap = false) }
                }
            }

            SettingBlock("Default mode") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    ChoiceButton("Active", prefs.defaultMode == RunMode.ACTIVE, Modifier.weight(1f)) {
                        Preferences.update { it.copy(defaultMode = RunMode.ACTIVE) }
                    }
                    ChoiceButton("Passive", prefs.defaultMode == RunMode.PASSIVE, Modifier.weight(1f)) {
                        Preferences.update { it.copy(defaultMode = RunMode.PASSIVE) }
                    }
                }
            }

            val onParsed = passiveOnInput.toIntOrNull()
            val onValid = onParsed != null && onParsed in 1..3600
            val offParsed = passiveOffInput.toIntOrNull()
            val offValid = offParsed != null && offParsed in 1..3600
            SettingBlock("Passive cycle (seconds)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    OutlinedTextField(
                        value = passiveOnInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }
                            passiveOnInput = filtered
                            filtered.toIntOrNull()?.let { n ->
                                if (n in 1..3600) Preferences.update { it.copy(passiveOnSec = n) }
                            }
                        },
                        label = { Text("Active sec") },
                        isError = !onValid,
                        supportingText = if (!onValid) { { Text("1–3600") } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = passiveOffInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }
                            passiveOffInput = filtered
                            filtered.toIntOrNull()?.let { n ->
                                if (n in 1..3600) Preferences.update { it.copy(passiveOffSec = n) }
                            }
                        },
                        label = { Text("Sleep sec") },
                        isError = !offValid,
                        supportingText = if (!offValid) { { Text("1–3600") } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            var sliderThreads by remember(prefs.threadsPerSource) {
                mutableFloatStateOf(prefs.threadsPerSource.toFloat())
            }
            SettingBlock("Threads per source: ${sliderThreads.toInt().coerceIn(2, 16)}") {
                Slider(
                    value = sliderThreads,
                    onValueChange = { sliderThreads = it },
                    onValueChangeFinished = {
                        val committed = sliderThreads.toInt().coerceIn(2, 16)
                        if (committed != prefs.threadsPerSource) {
                            Preferences.update { it.copy(threadsPerSource = committed) }
                        }
                    },
                    valueRange = 2f..16f,
                    steps = 13,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        SettingsSection("DISPLAY & CONTROL") {
            SwitchRow("Show speed chart", prefs.showSpeedChart) {
                Preferences.update { it.copy(showSpeedChart = !it.showSpeedChart) }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow("Confirm before stop", prefs.confirmStop) {
                Preferences.update { it.copy(confirmStop = !it.confirmStop) }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow("Keep screen on while running", prefs.keepScreenOn) {
                Preferences.update { it.copy(keepScreenOn = !it.keepScreenOn) }
            }
        }

        SettingsSection("SOURCES") {
            val statusByLabel = remember(sourceStatus) { sourceStatus.associateBy { it.label } }
            val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
            val checkedText = remember(lastSourceCheck) {
                if (lastSourceCheck > 0L) timeFormat.format(Date(lastSourceCheck)) else "never"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Last checked: $checkedText",
                        style = MaterialTheme.typography.bodySmall.merge(
                            TextStyle(fontFeatureSettings = "tnum"),
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (sourceChecking) {
                        Text(
                            "Checking sources…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(Spacing.sm))
                Button(
                    onClick = { SourceHealth.refresh(context) },
                    enabled = !sourceChecking,
                    contentPadding = PaddingValues(horizontal = Spacing.md),
                    modifier = Modifier.height(Spacing.xxl),
                ) { Text("REFRESH", maxLines = 1, softWrap = false) }
            }

            val allSources = (SourceCatalog.DEFAULT_URLS + prefs.customSources).distinct()
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                allSources.forEach { url ->
                    val label = SourceCatalog.label(url)
                    val status = statusByLabel[label]?.state ?: SourceState.PENDING
                    val isCustom = prefs.customSources.contains(url) && !SourceCatalog.DEFAULT_URLS.contains(url)
                    SourceSettingsItem(
                        label = label,
                        state = status,
                        isDisabled = prefs.disabledSources.contains(url),
                        isCustom = isCustom,
                        onToggle = { enabled ->
                            Preferences.update { current ->
                                val disabled = current.disabledSources.toMutableSet()
                                if (enabled) disabled.remove(url) else disabled.add(url)
                                current.copy(disabledSources = disabled)
                            }
                        },
                        onRemove = if (isCustom) {
                            {
                                Preferences.update { current ->
                                    current.copy(
                                        customSources = current.customSources - url,
                                        disabledSources = current.disabledSources - url,
                                    )
                                }
                            }
                        } else null,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.Top,
            ) {
                OutlinedTextField(
                    value = newSource,
                    onValueChange = {
                        newSource = it
                        if (sourceError.isNotEmpty()) sourceError = ""
                    },
                    label = { Text("Custom source URL") },
                    placeholder = { Text("https://example.com/100MB.bin") },
                    isError = sourceError.isNotEmpty(),
                    supportingText = if (sourceError.isNotEmpty()) {
                        { Text(sourceError) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val url = newSource.trim()
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            Preferences.update { it.copy(customSources = it.customSources + url) }
                            newSource = ""
                            sourceError = ""
                            SourceHealth.refresh(context)
                        } else {
                            sourceError = "Use http:// or https://"
                        }
                    },
                    contentPadding = PaddingValues(horizontal = Spacing.md),
                    modifier = Modifier.padding(top = 8.dp).height(Spacing.xxl),
                ) { Text("ADD", maxLines = 1, softWrap = false) }
            }
        }

        SettingsSection("NOTIFICATIONS") {
            SwitchRow("Alert when target reached", prefs.notifyTarget) {
                Preferences.update { it.copy(notifyTarget = !it.notifyTarget) }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow("Alert when session stops", prefs.notifyStopped) {
                Preferences.update { it.copy(notifyStopped = !it.notifyStopped) }
            }
        }

        SettingsSection("POWER") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = if (ignoringBattery) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        shape = RoundedCornerShape(Radius.md),
                    )
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (ignoringBattery) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (ignoringBattery) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (ignoringBattery) "Unrestricted (No restrictions)" else "Restricted",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (ignoringBattery) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                    )
                    Text(
                        if (ignoringBattery) {
                            "Background sessions will not be throttled by battery saver."
                        } else {
                            "Android may pause downloads when screen is off."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ignoringBattery) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                    )
                }
            }
            Button(
                onClick = {
                    val primaryIntent = if (ignoringBattery) {
                        Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.parse("package:${context.packageName}"))
                    } else {
                        Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            .setData(Uri.parse("package:${context.packageName}"))
                    }
                    try {
                        context.startActivity(primaryIntent)
                    } catch (_: ActivityNotFoundException) {
                        runCatching {
                            context.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }
                },
                colors = if (ignoringBattery) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.fillMaxWidth().height(Spacing.xxl),
            ) {
                Text(
                    if (ignoringBattery) "Battery settings" else "Ignore battery optimization",
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        SettingsSection("HISTORY") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(
                    onClick = { exportLauncher.launch("net-data-sessions.csv") },
                    modifier = Modifier.fillMaxWidth().height(Spacing.xxl),
                ) { Text("Export CSV", maxLines = 1, softWrap = false) }
                Button(
                    onClick = { confirmClear = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.fillMaxWidth().height(Spacing.xxl),
                ) { Text("Clear history", maxLines = 1, softWrap = false) }
                if (historyNotice.isNotEmpty()) {
                    Text(
                        historyNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        SettingsSection("ABOUT") {
            val version = remember {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrDefault("?")
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Net Data Reacher $version", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Burns mobile data toward a target and records every session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("All recorded sessions will be deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch(Dispatchers.IO) {
                        repository.clearAll()
                        withContext(Dispatchers.Main) {
                            if (SessionStore.activeSessionId.value <= 0L) {
                                SessionStore.state.value = SessionSnapshot()
                                SessionStore.speedHistory.value = emptyList()
                            }
                            SessionStore.historyVersion.value++
                            historyNotice = "Session history cleared."
                        }
                    }
                }) { Text("CLEAR", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("CANCEL") } },
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                content = content,
            )
        }
    }
}

@Composable
private fun SettingBlock(label: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = Spacing.sm),
        )
        Switch(checked = checked, onCheckedChange = { onChange() })
    }
}

@Composable
private fun ChoiceButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 4.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier.height(Spacing.xxl),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SourceSettingsItem(
    label: String,
    state: SourceState,
    isDisabled: Boolean,
    isCustom: Boolean,
    onToggle: (Boolean) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val (bg, statusText, statusColor) = when (state) {
        SourceState.OK -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            "OK",
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        SourceState.RATE_LIMITED -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            "RATE LIMITED",
            MaterialTheme.colorScheme.onErrorContainer,
        )
        SourceState.OFFLINE -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            "OFFLINE",
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SourceState.PENDING -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            "NOT CHECKED",
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = bg, shape = RoundedCornerShape(Radius.md))
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (isDisabled) "$statusText • DISABLED" else statusText,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
            )
        }
        if (isCustom && onRemove != null) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(Spacing.xxl),
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Remove custom source",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        Switch(
            checked = !isDisabled,
            onCheckedChange = { onToggle(it) },
        )
    }
}
