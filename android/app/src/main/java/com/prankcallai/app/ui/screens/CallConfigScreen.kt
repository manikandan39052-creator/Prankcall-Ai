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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prankcallai.app.data.model.AiCharacter
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.PrankCallConfig
import com.prankcallai.app.data.model.ProviderStatusUi
import com.prankcallai.app.ui.components.CharacterAvatar
import com.prankcallai.app.ui.theme.AccentCyan
import com.prankcallai.app.ui.theme.ElectricPurple
import com.prankcallai.app.ui.theme.EmeraldGlow
import com.prankcallai.app.ui.theme.NeonBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallConfigScreen(
    config: PrankCallConfig,
    characters: List<AiCharacter>,
    providerStatus: ProviderStatusUi,
    onBack: () -> Unit,
    onModeChange: (AppMode) -> Unit,
    onSelectCharacter: (String) -> Unit,
    onSelectLanguage: (CallLanguage) -> Unit,
    onSelectScenario: (String) -> Unit,
    onSelectCallerId: (String) -> Unit,
    onDurationChange: (Int) -> Unit,
    onDisclosureChange: (Boolean) -> Unit,
    onConsentChange: (Boolean) -> Unit,
    onTranscribeChange: (Boolean) -> Unit,
    onStartCall: () -> Unit
) {
    val activeCharacter = characters.firstOrNull { it.id == config.characterId } ?: characters.first()
    val estimatedCostInr = if (config.mode == AppMode.REAL_CALL_MODE && providerStatus.estimatedCostPerMinInr != null) {
        (config.durationLimitSec / 60.0) * providerStatus.estimatedCostPerMinInr
    } else {
        0.0
    }
    val canStart = config.aiDisclosureConfirmed &&
        config.recipientConsentConfirmed &&
        (config.mode == AppMode.FREE_DEV_MODE || config.isPhoneValid())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = { Text("Call Configuration") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mode & Cost Banner
            item {
                val isReal = config.mode == AppMode.REAL_CALL_MODE
                val accent = if (isReal) ElectricPurple else EmeraldGlow
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AppMode.entries.forEach { m ->
                            val selected = m == config.mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) accent.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface)
                                    .clickable { onModeChange(m) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(m.shortLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(
                        text = if (isReal) {
                            "Paid telecom call to ${config.fullE164Number.ifEmpty { "(enter number first)" }} • Est. max ₹${"%.2f".format(estimatedCostInr)}"
                        } else {
                            "Free Development Mode • Local AI & TTS test • ₹0 (no phone call dialed)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Character Strip
            item {
                CfgSection("Character: ${activeCharacter.name}") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(characters, key = { it.id }) { character ->
                            val selected = character.id == config.characterId
                            val accent = Color(character.accentHex)
                            Column(
                                modifier = Modifier
                                    .width(88.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .border(if (selected) 1.6.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                    .clickable { onSelectCharacter(character.id) }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CharacterAvatar(character = character, size = 40.dp)
                                Text(character.name.substringBefore(" "), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // Language
            item {
                CfgSection("Language") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        CallLanguage.entries.forEach { lang ->
                            val selected = lang == config.language
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) ElectricPurple.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .border(if (selected) 1.4.dp else 1.dp, if (selected) ElectricPurple else MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                    .clickable { onSelectLanguage(lang) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lang.shortLabel, style = MaterialTheme.typography.labelMedium, color = if (selected) AccentCyan else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }

            // Conversation Scenario
            item {
                CfgSection("Conversation Scenario") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        activeCharacter.scenarios.forEach { scenario ->
                            val selected = scenario == config.scenario
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) NeonBlue.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .border(if (selected) 1.4.dp else 1.dp, if (selected) NeonBlue else MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                    .clickable { onSelectScenario(scenario) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(scenario, style = MaterialTheme.typography.bodyMedium, color = if (selected) AccentCyan else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }

            // Authorized Caller ID Selector (when multiple ExoPhones exist)
            if (config.mode == AppMode.REAL_CALL_MODE) {
                item {
                    CfgSection("Authorized Outbound Caller ID") {
                        if (providerStatus.authorizedCallerIds.isEmpty()) {
                            Text(
                                text = "No provider-authorized ExoPhone reported yet. Configure EXOTEL_CALLER_IDS on your FastAPI server before placing real calls.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFF59E0B)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                providerStatus.authorizedCallerIds.forEach { number ->
                                    val selected = number == config.selectedCallerId.ifBlank { providerStatus.authorizedCallerIds.first() }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) EmeraldGlow.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant)
                                            .border(if (selected) 1.4.dp else 1.dp, if (selected) EmeraldGlow else MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                            .clickable { onSelectCallerId(number) }
                                            .padding(12.dp)
                                    ) {
                                        Text(number, style = MaterialTheme.typography.titleSmall, color = if (selected) EmeraldGlow else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Duration Limit
            item {
                val mins = config.durationLimitSec / 60
                CfgSection("Duration Limit: $mins min (${config.durationLimitSec}s)") {
                    Slider(
                        value = (config.durationLimitSec / 60).toFloat(),
                        onValueChange = { onDurationChange((it.toInt().coerceIn(1, 10)) * 60) },
                        valueRange = 1f..10f,
                        steps = 8,
                        colors = SliderDefaults.colors(thumbColor = AccentCyan, activeTrackColor = ElectricPurple)
                    )
                }
            }

            // Mandatory Consent & Disclosure Checkboxes
            item {
                CfgSection("Safety & Consent Confirmations") {
                    ConsentCheckRow(
                        checked = config.aiDisclosureConfirmed,
                        label = "I confirm the AI will disclose it is calling from PrankCall AI at the start of the call.",
                        onCheckedChange = onDisclosureChange
                    )
                    ConsentCheckRow(
                        checked = config.recipientConsentConfirmed,
                        label = "I confirm the recipient agreed to receive this lighthearted AI call.",
                        onCheckedChange = onConsentChange
                    )
                    ConsentCheckRow(
                        checked = config.consentToTranscribe,
                        label = "Save call transcript locally (optional; can be deleted anytime).",
                        onCheckedChange = onTranscribeChange
                    )
                }
            }
        }

        // Launch Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Button(
                onClick = onStartCall,
                enabled = canStart,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(
                        if (canStart) Brush.horizontalGradient(listOf(ElectricPurple, NeonBlue, AccentCyan))
                        else Brush.horizontalGradient(listOf(Color(0xFF2B3354), Color(0xFF2B3354))),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White)
                    Text(
                        text = if (config.mode == AppMode.REAL_CALL_MODE) "START REAL CALL" else "START FREE DEV TEST",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun CfgSection(title: String, content: @Composable () -> Unit) {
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
private fun ConsentCheckRow(checked: Boolean, label: String, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = ElectricPurple, checkmarkColor = Color.White)
        )
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
