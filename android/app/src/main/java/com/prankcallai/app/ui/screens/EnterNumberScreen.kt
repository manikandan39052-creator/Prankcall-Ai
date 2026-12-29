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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.data.model.PrankCallConfig
import com.prankcallai.app.data.model.ProviderStatusUi
import com.prankcallai.app.data.model.SUPPORTED_COUNTRY_CODES
import com.prankcallai.app.ui.components.AiDisclosureBadge
import com.prankcallai.app.ui.theme.AccentCyan
import com.prankcallai.app.ui.theme.CallRed
import com.prankcallai.app.ui.theme.ElectricPurple
import com.prankcallai.app.ui.theme.EmeraldGlow
import com.prankcallai.app.ui.theme.NeonBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterNumberScreen(
    config: PrankCallConfig,
    providerStatus: ProviderStatusUi,
    onBack: () -> Unit,
    onCountryCodeChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onRecipientNameChange: (String) -> Unit,
    onModeChange: (AppMode) -> Unit,
    onContinueToConfig: () -> Unit
) {
    var countryMenuExpanded by remember { mutableStateOf(false) }
    val selectedCountry = SUPPORTED_COUNTRY_CODES.firstOrNull { it.dialCode == config.countryCode }
        ?: SUPPORTED_COUNTRY_CODES.first()
    val phoneValid = config.isPhoneValid()
    val canProceed = config.mode == AppMode.FREE_DEV_MODE || phoneValid

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = { Text("Enter Recipient Number") },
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
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                AiDisclosureBadge("Only call numbers that agreed to receive AI calls")
            }

            // Two distinct modes selector
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Calling Mode", style = MaterialTheme.typography.titleSmall, color = AccentCyan)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        AppMode.entries.forEach { mode ->
                            val selected = config.mode == mode
                            val borderColor = if (mode == AppMode.REAL_CALL_MODE) ElectricPurple else EmeraldGlow
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) borderColor.copy(alpha = 0.2f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .border(
                                        width = if (selected) 1.6.dp else 1.dp,
                                        color = if (selected) borderColor else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onModeChange(mode) }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = mode.shortLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) borderColor else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (mode == AppMode.FREE_DEV_MODE) "Local AI • ₹0" else "Exotel Paid Call",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Friend name + Country Code + Phone input
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Recipient Details", style = MaterialTheme.typography.titleSmall, color = AccentCyan)

                    OutlinedTextField(
                        value = config.recipientName,
                        onValueChange = onRecipientNameChange,
                        label = { Text("Friend's Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                    .clickable { countryMenuExpanded = true }
                                    .padding(horizontal = 12.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${selectedCountry.flag} ${selectedCountry.dialCode}", fontWeight = FontWeight.Bold)
                            }
                            DropdownMenu(
                                expanded = countryMenuExpanded,
                                onDismissRequest = { countryMenuExpanded = false }
                            ) {
                                SUPPORTED_COUNTRY_CODES.forEach { cc ->
                                    DropdownMenuItem(
                                        text = { Text("${cc.flag} ${cc.name} (${cc.dialCode})") },
                                        onClick = {
                                            onCountryCodeChange(cc.dialCode)
                                            countryMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = config.localPhoneNumber,
                            onValueChange = onPhoneChange,
                            label = { Text("Mobile Number") },
                            placeholder = { Text("9876543210") },
                            leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = if (phoneValid) EmeraldGlow else AccentCyan
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Live E.164 validation feedback
                    if (config.localPhoneNumber.isNotBlank() || config.mode == AppMode.REAL_CALL_MODE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (phoneValid) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (phoneValid) EmeraldGlow else CallRed
                            )
                            Text(
                                text = if (phoneValid) {
                                    "Valid E.164 number: ${config.fullE164Number}"
                                } else {
                                    "Enter a valid mobile number (8–15 digits total with country code)."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (phoneValid) EmeraldGlow else CallRed
                            )
                        }
                    }
                }
            }

            // Authorized Caller ID Confirmation Preview
            item {
                val activeCallerId = when {
                    config.mode == AppMode.FREE_DEV_MODE -> "DEV-LOCAL-AI (No real caller ID broadcast)"
                    providerStatus.authorizedCallerIds.isNotEmpty() ->
                        config.selectedCallerId.ifBlank { providerStatus.authorizedCallerIds.first() }
                    else -> "Not configured on server yet (Exotel ExoPhone required)"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, ElectricPurple.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Configured Outbound Caller ID", style = MaterialTheme.typography.labelMedium, color = AccentCyan)
                    Text(activeCallerId, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "Personal numbers are hidden when an authorized provider virtual number (ExoPhone) is configured. Arbitrary spoofing is strictly disabled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Button(
                onClick = onContinueToConfig,
                enabled = canProceed,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(
                        if (canProceed) Brush.horizontalGradient(listOf(ElectricPurple, NeonBlue))
                        else Brush.horizontalGradient(listOf(Color(0xFF2B3354), Color(0xFF2B3354))),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Confirm & Configure Call", fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = Color.White)
                }
            }
        }
    }
}
