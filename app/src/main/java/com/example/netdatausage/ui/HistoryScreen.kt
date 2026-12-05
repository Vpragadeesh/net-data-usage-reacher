package com.example.netdatausage.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.netdatausage.SessionStore
import com.example.netdatausage.data.SessionRepository
import com.example.netdatausage.engine.Formatters
import com.example.netdatausage.engine.SessionSummary
import com.example.netdatausage.engine.StopReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(viewModel: MainViewModel, padding: PaddingValues) {
    val context = LocalContext.current
    val repository = remember { SessionRepository(context.applicationContext) }
    val version by viewModel.historyVersion.collectAsState()
    var sessions by remember { mutableStateOf<List<SessionSummary>>(emptyList()) }
    var totals by remember { mutableStateOf(Pair(0, 0L)) }
    var selected by remember { mutableStateOf<SessionSummary?>(null) }
    var confirmDelete by remember { mutableStateOf<SessionSummary?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(version) {
        withContext(Dispatchers.IO) {
            sessions = repository.all()
            totals = repository.totals()
        }
    }

    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionHeader("SUMMARY")
        Card(
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(Spacing.md),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        "Total Sessions",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${totals.first}",
                        style = MaterialTheme.typography.headlineMedium.merge(
                            TextStyle(fontFeatureSettings = "tnum"),
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "Total Transferred",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        Formatters.formatBytes(totals.second),
                        style = MaterialTheme.typography.headlineMedium.merge(
                            TextStyle(fontFeatureSettings = "tnum"),
                        ),
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }

        SectionHeader("SESSIONS")
        if (sessions.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.List,
                        contentDescription = null,
                        modifier = Modifier.size(Spacing.xxl),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    Text(
                        "No sessions yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(Spacing.xs))
                    Text(
                        "Even a 10-second run will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(sessions, key = { it.id }) { session ->
                    HistorySessionCard(
                        session = session,
                        dateFormat = dateFormat,
                        onClick = { selected = session },
                    )
                }
            }
        }
    }

    selected?.let { session ->
        val durationText = session.endedAt?.let {
            Formatters.formatEta((it - session.startedAt).coerceAtLeast(0L))
        } ?: "In progress"
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("Session detail") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    DetailRow("Started", dateFormat.format(Date(session.startedAt)))
                    DetailRow("Ended", session.endedAt?.let { dateFormat.format(Date(it)) } ?: "In progress")
                    DetailRow("Duration", durationText)
                    DetailRow("Transferred", Formatters.formatBytes(session.transferredBytes))
                    DetailRow("Target", Formatters.formatBytes(session.targetBytes))
                    DetailRow("Device mobile (approx)", "+${Formatters.formatBytes(session.deviceDeltaBytes)}")
                    DetailRow("Mode", session.mode.name)
                    DetailRow("Stop reason", session.stopReason.name)
                }
            },
            confirmButton = {
                TextButton(onClick = { selected = null }) { Text("CLOSE") }
            },
            dismissButton = {
                if (session.endedAt != null) {
                    TextButton(onClick = {
                        confirmDelete = session
                        selected = null
                    }) {
                        Text("DELETE", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        )
    }

    confirmDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete session?") },
            text = { Text("This will permanently remove the session from history.") },
            confirmButton = {
                TextButton(onClick = {
                    val targetId = session.id
                    confirmDelete = null
                    scope.launch(Dispatchers.IO) {
                        repository.delete(targetId)
                        withContext(Dispatchers.Main) {
                            SessionStore.historyVersion.value++
                        }
                    }
                }) { Text("DELETE", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("CANCEL") } },
        )
    }
}

@Composable
fun HistorySessionCard(
    session: SessionSummary,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit,
) {
    val stopReasonColor = when (session.stopReason) {
        StopReason.TARGET -> MaterialTheme.colorScheme.tertiary
        StopReason.USER -> MaterialTheme.colorScheme.primary
        StopReason.NO_SOURCES, StopReason.ERROR -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(dateFormat.format(Date(session.startedAt)), style = MaterialTheme.typography.titleMedium)
                Text(
                    Formatters.formatBytes(session.transferredBytes),
                    style = MaterialTheme.typography.titleMedium.merge(
                        TextStyle(fontFeatureSettings = "tnum"),
                    ),
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Mode: ${session.mode.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Stopped: ${session.stopReason.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = stopReasonColor,
                )
            }
        }
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.merge(TextStyle(fontFeatureSettings = "tnum")),
        )
    }
}
