package com.example.netdatausage.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.netdatausage.SessionStore
import com.example.netdatausage.data.Preferences
import com.example.netdatausage.data.SessionRepository
import com.example.netdatausage.engine.Formatters
import com.example.netdatausage.engine.RunState
import com.example.netdatausage.engine.SessionSnapshot
import com.example.netdatausage.engine.SourceState
import com.example.netdatausage.service.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(viewModel: MainViewModel = viewModel()) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val selectedTab by remember { derivedStateOf { pagerState.targetPage } }
    val version by viewModel.historyVersion.collectAsState()
    val activeId by SessionStore.activeSessionId.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previousBytes by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                SessionStore.historyVersion.value++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(version, activeId) {
        withContext(Dispatchers.IO) {
            previousBytes = SessionRepository(context.applicationContext)
                .totalsExcluding(activeId).second
        }
    }

    BackHandler(enabled = pagerState.currentPage != 0) {
        scope.launch { pagerState.animateScrollToPage(0, animationSpec = tween(180)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Net Data Reacher") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { scope.launch { pagerState.animateScrollToPage(0, animationSpec = tween(180)) } },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("Run") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { scope.launch { pagerState.animateScrollToPage(1, animationSpec = tween(180)) } },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text("History") },
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { scope.launch { pagerState.animateScrollToPage(2, animationSpec = tween(180)) } },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Settings") },
                )
            }
        },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapPositionalThreshold = 0.25f,
                snapAnimationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ),
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (page) {
                0 -> RunScreen(
                    viewModel = viewModel,
                    padding = padding,
                    previousBytes = previousBytes,
                    activeSessionId = activeId,
                    onOpenSettings = { scope.launch { pagerState.animateScrollToPage(2, animationSpec = tween(180)) } },
                )
                1 -> HistoryScreen(viewModel, padding)
                2 -> SettingsScreen(padding)
            }
        }
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun StatRow(label: String, value: String, showDivider: Boolean = false) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium.merge(
                    TextStyle(fontFeatureSettings = "tnum"),
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

@Composable
private fun RunStateBadge(runState: RunState) {
    val (container, content) = when (runState) {
        RunState.RUNNING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        RunState.CHECKING, RunState.PAUSED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        RunState.ERROR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        RunState.IDLE, RunState.STOPPED -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = container,
        shape = RoundedCornerShape(Radius.full),
    ) {
        Text(
            text = runState.name,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        )
    }
}

@Composable
private fun SpeedChart(values: List<Double>) {
    val color = MaterialTheme.colorScheme.primary
    if (values.size < 2) {
        Text(
            "Speed graph appears while downloading",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = Spacing.xs),
        )
        return
    }
    val maxValue = (values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    val strokePath = remember { Path() }
    val fillPath = remember { Path() }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "SPEED (RECENT)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Peak: ${Formatters.formatSpeed(maxValue)}",
                style = MaterialTheme.typography.labelSmall.merge(
                    TextStyle(fontFeatureSettings = "tnum"),
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
        ) {
            val step = size.width / (values.size - 1)
            strokePath.reset()
            fillPath.reset()
            fillPath.moveTo(0f, size.height)
            values.forEachIndexed { index, value ->
                val x = index * step
                val y = size.height - ((value / maxValue) * size.height * 0.85f).toFloat()
                if (index == 0) strokePath.moveTo(x, y) else strokePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            fillPath.lineTo(size.width, size.height)
            fillPath.close()
            drawPath(
                strokePath,
                color = color.copy(alpha = 0.85f),
                style = Stroke(width = 3f, cap = StrokeCap.Round),
            )
            drawPath(
                fillPath,
                color = color.copy(alpha = 0.12f),
                style = Fill,
            )
        }
    }
}

@Composable
private fun SourceStatusItem(
    label: String,
    state: SourceState,
) {
    val (bg, iconTint, badgeBg, badgeFg, badgeText) = when (state) {
        SourceState.OK -> SourceColors(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.onTertiary,
            "OK",
        )
        SourceState.RATE_LIMITED -> SourceColors(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.onError,
            "LIMITED",
        )
        SourceState.OFFLINE -> SourceColors(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.outline,
            MaterialTheme.colorScheme.onSurface,
            "OFFLINE",
        )
        SourceState.PENDING -> SourceColors(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.outline,
            MaterialTheme.colorScheme.onSurface,
            "PENDING",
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
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = when (state) {
                    SourceState.OK -> Icons.Default.CheckCircle
                    SourceState.RATE_LIMITED -> Icons.Default.Warning
                    SourceState.OFFLINE, SourceState.PENDING -> Icons.Default.Close
                },
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(Spacing.sm))
        Box(
            modifier = Modifier
                .background(color = badgeBg, shape = RoundedCornerShape(Radius.full))
                .padding(horizontal = Spacing.sm, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = badgeFg,
                maxLines = 1,
            )
        }
    }
}

private data class SourceColors(
    val bg: androidx.compose.ui.graphics.Color,
    val iconTint: androidx.compose.ui.graphics.Color,
    val badgeBg: androidx.compose.ui.graphics.Color,
    val badgeFg: androidx.compose.ui.graphics.Color,
    val badgeText: String,
)

@Composable
private fun RunScreen(
    viewModel: MainViewModel,
    padding: PaddingValues,
    previousBytes: Long,
    activeSessionId: Long,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var permissionMessage by remember { mutableStateOf("") }
    var confirmStopDialog by remember { mutableStateOf(false) }
    val prefs by Preferences.state.collectAsState()
    val speedHistory by SessionStore.speedHistory.collectAsState()
    val backgroundSources by SessionStore.sourceStatus.collectAsState()
    val sourceChecking by SessionStore.sourceChecking.collectAsState()

    val startImmediately = {
        val intent = Intent(context, DownloadService::class.java)
            .setAction(DownloadService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startImmediately() else permissionMessage = "Notification permission is required to keep the session visible."
    }

    fun requestStart() {
        permissionMessage = ""
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startImmediately()
        }
    }

    fun sendAction(action: String) {
        context.startService(Intent(context, DownloadService::class.java).setAction(action))
    }

    val isChecking = state.state == RunState.CHECKING
    val active = isChecking || state.state == RunState.RUNNING || state.state == RunState.PAUSED
    val canStart = state.state == RunState.IDLE || state.state == RunState.STOPPED || state.state == RunState.ERROR
    val progressBytes = if (active || activeSessionId > 0L) previousBytes + state.transferredBytes else previousBytes
    val effectiveTargetBytes = (prefs.defaultTargetGb * 1024.0 * 1024.0 * 1024.0).toLong().coerceAtLeast(1L)
    val remainingBytes = (effectiveTargetBytes - progressBytes).coerceAtLeast(0L)
    val fractionDouble = if (effectiveTargetBytes > 0L) {
        (progressBytes.toDouble() / effectiveTargetBytes.toDouble()).coerceIn(0.0, 1.0)
    } else 0.0
    val fractionAnim by animateFloatAsState(
        targetValue = fractionDouble.toFloat(),
        animationSpec = tween(Motion.medium),
        label = "progressFraction",
    )
    val percentText = String.format(Locale.US, "%06.3f%%", fractionDouble * 100.0)
    val etaMs = if (active && state.speedBps > 0.0) ((remainingBytes / state.speedBps) * 1000.0).toLong() else -1L

    DisposableEffect(prefs.keepScreenOn, active) {
        val activity = context as? Activity
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (prefs.keepScreenOn && active) activity?.window?.addFlags(flag) else activity?.window?.clearFlags(flag)
        onDispose { activity?.window?.clearFlags(flag) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        val targetLabel = if (prefs.defaultTargetGb % 1.0 == 0.0) {
            prefs.defaultTargetGb.toLong().toString()
        } else {
            prefs.defaultTargetGb.toString()
        }
        Card(
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Spacing.xxl)
                    .padding(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Target: $targetLabel GB  ·  ${prefs.defaultMode.name}",
                    style = MaterialTheme.typography.titleSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum"),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Edit",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        SectionHeader("PROGRESS")
        Card(
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(Spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.size(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        progress = { fractionAnim },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 14.dp,
                        strokeCap = StrokeCap.Round,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = Spacing.lg),
                    ) {
                        if (canStart) {
                            Text(
                                percentText,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            Button(
                                onClick = { requestStart() },
                                contentPadding = PaddingValues(horizontal = Spacing.md),
                                modifier = Modifier.height(Spacing.xxl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary,
                                ),
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(Spacing.xs))
                                Text("START", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                            }
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            Text(
                                Formatters.formatBytes(progressBytes),
                                style = MaterialTheme.typography.bodySmall.merge(
                                    TextStyle(fontFeatureSettings = "tnum"),
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                percentText,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                Formatters.formatBytes(progressBytes),
                                style = MaterialTheme.typography.bodyMedium.merge(
                                    TextStyle(fontFeatureSettings = "tnum"),
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(Spacing.sm))
                Text(
                    "of ${Formatters.formatBytes(effectiveTargetBytes)}",
                    style = MaterialTheme.typography.titleMedium.merge(
                        TextStyle(fontFeatureSettings = "tnum"),
                    ),
                    textAlign = TextAlign.Center,
                )
                if (previousBytes > 0L) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        if (activeSessionId > 0L) {
                            "Session: ${Formatters.formatBytes(state.transferredBytes)} • History: ${Formatters.formatBytes(previousBytes)}"
                        } else {
                            "Continued from history: ${Formatters.formatBytes(previousBytes)}"
                        },
                        style = MaterialTheme.typography.bodySmall.merge(
                            TextStyle(fontFeatureSettings = "tnum"),
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        if (active) {
            SectionHeader("CONTROLS")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Button(
                    onClick = {
                        if (state.state == RunState.PAUSED) {
                            sendAction(DownloadService.ACTION_RESUME)
                        } else {
                            sendAction(DownloadService.ACTION_PAUSE)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).height(Spacing.xxl),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.state == RunState.PAUSED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        contentColor = if (state.state == RunState.PAUSED) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondary,
                    ),
                ) {
                    Icon(
                        if (state.state == RunState.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(
                        if (state.state == RunState.PAUSED) "RESUME" else "PAUSE",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Button(
                    onClick = {
                        if (prefs.confirmStop) confirmStopDialog = true else sendAction(DownloadService.ACTION_STOP)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).height(Spacing.xxl),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text("STOP", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                }
            }
        }

        if (permissionMessage.isNotBlank() || state.message.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isChecking && permissionMessage.isBlank()) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                ),
            ) {
                Text(
                    permissionMessage.ifBlank { state.message },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isChecking && permissionMessage.isBlank()) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.padding(Spacing.md).fillMaxWidth(),
                )
            }
        }

        SectionHeader("LIVE STATS")
        Card(
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(modifier = Modifier.padding(Spacing.md)) {
                StatRow("Speed", Formatters.formatSpeed(state.speedBps), showDivider = true)
                StatRow("This session", Formatters.formatBytes(state.transferredBytes), showDivider = true)
                StatRow("Elapsed", Formatters.formatEta(state.elapsedMs), showDivider = true)
                StatRow("ETA", Formatters.formatEta(etaMs), showDivider = true)
                StatRow("Device mobile (approx)", "+${Formatters.formatBytes(state.deviceDeltaBytes)}", showDivider = true)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "State",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RunStateBadge(state.state)
                }
                if (prefs.showSpeedChart) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    SpeedChart(speedHistory)
                }
            }
        }

        SectionHeader("SOURCES")
        val displayedSources = if (state.sources.isNotEmpty()) state.sources else backgroundSources

        if (displayedSources.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Spacing.xl),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    Text(
                        if (isChecking || sourceChecking) "Checking sources…" else "Checking sources in background…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                displayedSources.forEach { source ->
                    SourceStatusItem(
                        label = source.label,
                        state = source.state,
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
            Row(
                modifier = Modifier.padding(Spacing.md),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    "Burns real mobile data. Carrier may throttle before target. " +
                        "App keeps its own byte count; device counter shown is approximate.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (confirmStopDialog) {
        AlertDialog(
            onDismissRequest = { confirmStopDialog = false },
            title = { Text("Stop session?") },
            text = { Text("Recorded data will be saved to history.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmStopDialog = false
                    sendAction(DownloadService.ACTION_STOP)
                }) { Text("STOP", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmStopDialog = false }) { Text("CANCEL") } },
        )
    }
}
