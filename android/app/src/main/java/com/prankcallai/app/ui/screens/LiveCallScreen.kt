package com.prankcallai.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.data.model.RealCallState
import com.prankcallai.app.data.model.Sender
import com.prankcallai.app.ui.components.AiDisclosureBadge
import com.prankcallai.app.ui.components.AnimatedWaveform
import com.prankcallai.app.ui.components.CharacterAvatar
import com.prankcallai.app.ui.components.InfoBanner
import com.prankcallai.app.ui.components.formatDuration
import com.prankcallai.app.ui.theme.AccentCyan
import com.prankcallai.app.ui.theme.CallRed
import com.prankcallai.app.ui.theme.DeepSpaceBg
import com.prankcallai.app.ui.theme.ElectricPurple
import com.prankcallai.app.ui.theme.EmeraldGlow
import com.prankcallai.app.ui.theme.NeonBlue
import com.prankcallai.app.ui.viewmodel.LiveCallState

@Composable
fun LiveCallScreen(
    state: LiveCallState,
    isSpeaking: Boolean,
    isListening: Boolean,
    partialSpeechText: String,
    bannerMessage: String?,
    onStartMic: () -> Unit,
    onStopMic: () -> Unit,
    onMicDenied: () -> Unit,
    onToggleMute: () -> Unit,
    onSendDevText: (String) -> Unit,
    onRetryDevResponse: () -> Unit,
    onEndCall: () -> Unit,
    onSwitchToDevModeAndRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onViewHistory: () -> Unit,
    onDoneHome: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onStartMic() else onMicDenied() }

    val stateColor = when (state.callState) {
        RealCallState.FAILED -> CallRed
        RealCallState.COMPLETED -> EmeraldGlow
        RealCallState.ANSWERED, RealCallState.AI_GREETING, RealCallState.LISTENING,
        RealCallState.THINKING, RealCallState.SPEAKING -> AccentCyan
        else -> ElectricPurple
    }

    val accent = Color(state.activeCharacter.accentHex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(accent.copy(alpha = 0.22f), DeepSpaceBg, DeepSpaceBg))
            )
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiDisclosureBadge(
                        if (state.mode == AppMode.REAL_CALL_MODE) {
                            "REAL CALL MODE • Exotel Provider State"
                        } else {
                            "FREE DEV MODE • ₹0 • Local AI Test"
                        }
                    )
                    // Real call state badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(stateColor.copy(alpha = 0.18f))
                            .border(1.dp, stateColor, RoundedCornerShape(50))
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${state.callState.name} • ${formatDuration(state.elapsedSeconds)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = stateColor
                        )
                    }
                }
            }

            if (bannerMessage != null) {
                item {
                    InfoBanner(
                        message = bannerMessage,
                        isError = true,
                        onDismiss = onDismissBanner,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Avatar + Number + Configured Caller ID
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CharacterAvatar(
                        character = state.activeCharacter,
                        size = 94.dp,
                        pulsing = !state.callState.isTerminal && state.callState != RealCallState.IDLE
                    )
                    Text(state.activeCharacter.name, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        text = "Recipient: ${state.config.fullE164Number.ifEmpty { "Local Dev Test" }} (${state.config.recipientName})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD5DBEF)
                    )
                    Text(
                        text = "Caller ID: ${state.activeCallerId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentCyan
                    )
                    if (state.providerCallSid != null) {
                        Text(
                            text = "Provider CallSid: ${state.providerCallSid} (${state.providerRawStatus ?: "active"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9AA3C2)
                        )
                    }
                    AnimatedWaveform(
                        isActive = isSpeaking || isListening || state.isGenerating ||
                            state.callState == RealCallState.RINGING || state.callState == RealCallState.SPEAKING,
                        accentStart = accent,
                        accentEnd = AccentCyan
                    )
                }
            }

            // AI Speech Status / Real Failure Message
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF13182B))
                        .border(1.dp, stateColor.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .padding(16.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = when {
                                state.callState == RealCallState.FAILED -> "Call Could Not Start"
                                isListening -> "Listening… $partialSpeechText"
                                state.isGenerating -> "AI Thinking…"
                                else -> "AI Speech Status (${state.activeProviderLabel})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = stateColor
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.latestSpeechText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Provider missing action buttons (honest UX!)
            if (state.callState == RealCallState.FAILED && state.providerMissingError) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Configure Backend & Exotel", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onSwitchToDevModeAndRetry,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Test in Free Development Mode (₹0)", color = EmeraldGlow)
                        }
                    }
                }
            }

            // Live conversation controls in FREE DEV MODE
            if (state.mode == AppMode.FREE_DEV_MODE && !state.callState.isTerminal) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                placeholder = { Text("Type reply (or 'stop calling' to test opt-out)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (draft.isNotBlank()) {
                                        onSendDevText(draft)
                                        draft = ""
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(ElectricPurple)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.White)
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isListening) EmeraldGlow else ElectricPurple)
                                    .clickable {
                                        if (isListening) onStopMic() else {
                                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                            if (ok) onStartMic() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Text(if (isListening) "Stop Mic" else "Speak", color = Color.White, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            IconButton(onClick = onToggleMute) {
                                Icon(if (state.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, contentDescription = "Mute TTS", tint = AccentCyan)
                            }
                            IconButton(onClick = onRetryDevResponse) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Retry AI", tint = NeonBlue)
                            }
                        }
                    }
                }
            }

            // Live State Timeline
            if (state.timelineEvents.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF101425))
                            .border(1.dp, Color(0xFF262D47), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Call State Timeline", style = MaterialTheme.typography.labelMedium, color = AccentCyan)
                        state.timelineEvents.takeLast(6).forEach { ev ->
                            Text("• $ev", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB4BCD6))
                        }
                    }
                }
            }

            // Recent Transcript Lines
            if (state.messages.isNotEmpty()) {
                items(state.messages.takeLast(6)) { msg ->
                    val isAi = msg.sender == Sender.AI
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isAi) Color(0xFF151B30) else ElectricPurple.copy(alpha = 0.35f))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "${if (isAi) state.activeCharacter.name else "You"}: ${msg.text}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            }

            // Primary End / Done Controls
            item {
                if (!state.callState.isTerminal) {
                    Button(
                        onClick = onEndCall,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = CallRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("END CALL", fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onViewHistory,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text("View Call History", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onDoneHome,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Back to Dashboard", color = AccentCyan)
                        }
                    }
                }
            }
        }
    }
}
