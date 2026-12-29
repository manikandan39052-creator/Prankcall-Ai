package com.prankcallai.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.ProviderStatusUi
import com.prankcallai.app.data.model.UserPreferences
import com.prankcallai.app.data.remote.OptOutApiItem
import com.prankcallai.app.ui.theme.AccentCyan
import com.prankcallai.app.ui.theme.CallRed
import com.prankcallai.app.ui.theme.ElectricPurple
import com.prankcallai.app.ui.theme.EmeraldGlow
import com.prankcallai.app.voice.VoiceOption

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    providerStatus: ProviderStatusUi,
    isCheckingProvider: Boolean,
    availableVoices: List<VoiceOption>,
    optOuts: List<OptOutApiItem>,
    onSaveBackendConfig: (String, String) -> Unit,
    onLanguageChange: (CallLanguage) -> Unit,
    onVoiceChange: (String) -> Unit,
    onSpeechSpeedChange: (Float) -> Unit,
    onAiDelayChange: (Int) -> Unit,
    onSoundEffectsChange: (Boolean) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onConsentTranscribeDefaultChange: (Boolean) -> Unit,
    onAddOptOut: (String) -> Unit,
    onRemoveOptOut: (String) -> Unit,
    onDeleteAllHistory: () -> Unit
) {
    var urlDraft by remember(preferences.backendBaseUrl) { mutableStateOf(preferences.backendBaseUrl) }
    var apiKeyDraft by remember(preferences.apiAuthToken) { mutableStateOf(preferences.apiAuthToken) }
    var optOutInput by remember { mutableStateOf("") }
    var voiceMenuOpen by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete all user data?") },
            text = { Text("Erases all local call records, transcripts, and requests deletion from the backend database.") },
            confirmButton = {
                TextButton(
                    onClick = { onDeleteAllHistory(); showDeleteConfirm = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = CallRed)
                ) { Text("Delete All", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
                Text("Provider, voice, language, AI, and privacy controls.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Provider Configuration
        item {
            SetCard("Telephony Provider & Backend (Exotel)") {
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = { Text("FastAPI Server URL") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("Optional API Auth Token (X-API-Key)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSaveBackendConfig(urlDraft, apiKeyDraft) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isCheckingProvider) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.height(18.dp))
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("Save & Check Provider Status", color = Color.White)
                    }
                }
                val tone = if (providerStatus.configured) EmeraldGlow else if (providerStatus.reachable) Color(0xFFF59E0B) else CallRed
                Text(providerStatus.statusMessage, style = MaterialTheme.typography.bodyMedium, color = tone)
                if (providerStatus.missingEnvVars.isNotEmpty()) {
                    Text(
                        text = "Missing server env vars: ${providerStatus.missingEnvVars.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (providerStatus.authorizedCallerIds.isNotEmpty()) {
                    Text(
                        text = "Authorized ExoPhones: ${providerStatus.authorizedCallerIds.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGlow
                    )
                }
            }
        }

        // Language Settings
        item {
            SetCard("Language Settings") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    CallLanguage.entries.forEach { lang ->
                        val selected = lang == preferences.defaultLanguage
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) ElectricPurple.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant)
                                .border(if (selected) 1.4.dp else 1.dp, if (selected) ElectricPurple else MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .clickable { onLanguageChange(lang) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lang.shortLabel, style = MaterialTheme.typography.labelMedium, color = if (selected) AccentCyan else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        // Voice & AI Settings
        item {
            SetCard("Voice & AI Settings") {
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { voiceMenuOpen = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = AccentCyan)
                        Text(
                            text = preferences.selectedVoiceName.ifBlank { "Auto-select TTS voice" },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    DropdownMenu(expanded = voiceMenuOpen, onDismissRequest = { voiceMenuOpen = false }) {
                        DropdownMenuItem(text = { Text("Auto-select TTS voice") }, onClick = { onVoiceChange(""); voiceMenuOpen = false })
                        availableVoices.forEach { v ->
                            DropdownMenuItem(text = { Text(v.label) }, onClick = { onVoiceChange(v.name); voiceMenuOpen = false })
                        }
                    }
                }
                Text("Speech Speed: ${"%.2f".format(preferences.speechSpeed)}x", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = preferences.speechSpeed,
                    onValueChange = onSpeechSpeedChange,
                    valueRange = 0.65f..1.55f,
                    colors = SliderDefaults.colors(thumbColor = AccentCyan, activeTrackColor = ElectricPurple)
                )
                Text("Dev Mode AI Delay: ${preferences.aiResponseDelayMs} ms", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = preferences.aiResponseDelayMs.toFloat(),
                    onValueChange = { onAiDelayChange(it.toInt()) },
                    valueRange = 150f..1800f,
                    colors = SliderDefaults.colors(thumbColor = AccentCyan, activeTrackColor = ElectricPurple)
                )
                ToggleLine("Sound Effects", "Call tone cues in app", preferences.soundEffectsEnabled, onSoundEffectsChange)
                ToggleLine("Dark Theme", "Electric neon theme (#090B14)", preferences.darkThemeEnabled, onDarkThemeChange)
            }
        }

        // Privacy & Opt-out
        item {
            SetCard("Privacy & Opt-Out List") {
                ToggleLine(
                    "Default Transcript Consent",
                    "Only store transcripts when enabled & consented",
                    preferences.consentToTranscribeDefault,
                    onConsentTranscribeDefaultChange
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = optOutInput,
                        onValueChange = { optOutInput = it },
                        placeholder = { Text("+919876543210") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (optOutInput.isNotBlank()) {
                                onAddOptOut(optOutInput.trim())
                                optOutInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CallRed)
                    ) { Text("Block", color = Color.White) }
                }
                optOuts.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Block, contentDescription = null, tint = CallRed)
                            Text(item.phoneNumber, style = MaterialTheme.typography.bodyMedium)
                        }
                        TextButton(onClick = { onRemoveOptOut(item.phoneNumber) }) { Text("Remove") }
                    }
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CallRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text("Delete All User Data")
                }
            }
        }
        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@Composable
private fun SetCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = AccentCyan)
        content()
    }
}

@Composable
private fun ToggleLine(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ElectricPurple)
        )
    }
}
