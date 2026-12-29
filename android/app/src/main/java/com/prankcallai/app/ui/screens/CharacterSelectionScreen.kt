package com.prankcallai.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prankcallai.app.data.model.AiCharacter
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.ui.components.CharacterAvatar
import com.prankcallai.app.ui.theme.AccentCyan
import com.prankcallai.app.ui.theme.ElectricPurple
import com.prankcallai.app.ui.theme.NeonBlue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CharacterSelectionScreen(
    characters: List<AiCharacter>,
    selectedCharacterId: String,
    previewLanguage: CallLanguage,
    onPreviewVoice: (AiCharacter) -> Unit,
    onSelectAndConfigure: (AiCharacter) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Select AI Character", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Six original fictional personas. Every call opens with a clear PrankCall AI disclosure.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(characters, key = { it.id }) { character ->
            val selected = character.id == selectedCharacterId
            val accent = Color(character.accentHex)
            val greeting = (character.greetings[previewLanguage]
                ?: character.greetings[CallLanguage.ENGLISH].orEmpty())
                .replace("{friend}", "Friend")

            Card(
                onClick = { onSelectAndConfigure(character) },
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (selected) 1.8.dp else 1.dp,
                        color = if (selected) accent else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CharacterAvatar(character = character, size = 56.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(character.name, style = MaterialTheme.typography.titleMedium)
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = AccentCyan)
                                }
                            }
                            Text(character.tagline, style = MaterialTheme.typography.labelMedium, color = accent)
                        }
                    }

                    Text(character.personality, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        character.styleTraits.forEach { trait ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accent.copy(alpha = 0.14f))
                                    .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(50))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(trait, style = MaterialTheme.typography.labelSmall, color = accent)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp)
                    ) {
                        Text("“$greeting”", style = MaterialTheme.typography.bodyMedium)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onPreviewVoice(character) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = NeonBlue)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Voice Preview", color = NeonBlue)
                        }
                        Button(
                            onClick = { onSelectAndConfigure(character) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                            contentPadding = PaddingValues(),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .background(
                                    Brush.horizontalGradient(listOf(accent, ElectricPurple)),
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            Text("Select", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}
