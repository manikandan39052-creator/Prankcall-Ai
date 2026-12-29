package com.prankcallai.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prankcallai.app.ai.CharacterCatalog
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.data.model.CallHistoryItem
import com.prankcallai.app.data.model.Sender
import com.prankcallai.app.ui.components.CharacterAvatar
import com.prankcallai.app.ui.components.formatDuration
import com.prankcallai.app.ui.theme.AccentCyan
import com.prankcallai.app.ui.theme.CallRed
import com.prankcallai.app.ui.theme.ElectricPurple
import com.prankcallai.app.ui.theme.EmeraldGlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CallHistoryScreen(
    calls: List<CallHistoryItem>,
    onDeleteCall: (Long) -> Unit,
    onClearAll: () -> Unit
) {
    var expandedId by remember { mutableStateOf<Long?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Delete all call history?") },
            text = { Text("Deletes local Room records and sends a clear request to the configured backend.") },
            confirmButton = {
                TextButton(
                    onClick = { onClearAll(); showClearDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = CallRed)
                ) { Text("Clear All", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("Cancel") } }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Call History", style = MaterialTheme.typography.headlineMedium)
                    Text("${calls.size} logged calls", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (calls.isNotEmpty()) {
                    IconButton(onClick = { showClearDialog = true }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear all", tint = CallRed)
                    }
                }
            }
        }

        if (calls.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No calls recorded yet.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(calls, key = { it.id }) { call ->
                val expanded = expandedId == call.id
                val character = CharacterCatalog.findByName(call.characterName)
                val dateFmt = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                val modeColor = if (call.mode == AppMode.REAL_CALL_MODE) ElectricPurple else EmeraldGlow

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, if (expanded) modeColor else MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                        .clickable { expandedId = if (expanded) null else call.id }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CharacterAvatar(character = character, size = 46.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${call.characterName} → ${call.friendNickname}", style = MaterialTheme.typography.titleSmall)
                            Text(dateFmt.format(Date(call.startTime)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${call.mode.shortLabel} • ${call.status} • ${formatDuration(call.durationSeconds)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (call.status == "FAILED") CallRed else AccentCyan
                            )
                            Text(
                                text = "Caller ID: ${call.callerId}${if (call.recipientNumber.isNotBlank()) " • To: ${call.recipientNumber}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteCall(call.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = CallRed)
                        }
                        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            if (!call.consentToTranscribe) {
                                Text("Transcript storage disabled (no consent recorded).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else if (call.messages.isEmpty()) {
                                Text("No transcript captured for this call.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                call.messages.forEach { msg ->
                                    val isAi = msg.sender == Sender.AI
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(10.dp)
                                    ) {
                                        Text("${if (isAi) call.characterName else "Recipient"}: ${msg.text}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}
