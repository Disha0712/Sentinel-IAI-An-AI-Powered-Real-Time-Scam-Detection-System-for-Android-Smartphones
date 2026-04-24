package com.example.minorproject.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.minorproject.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FraudReportScreen(
    onBack: () -> Unit = {}
) {
    var scamType by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var scammerInfo by remember { mutableStateOf("") }
    var amountLost by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("") }
    var expandedScamType by remember { mutableStateOf(false) }
    var expandedPlatform by remember { mutableStateOf(false) }
    var isSubmitted by remember { mutableStateOf(false) }

    val scamTypes = listOf("OTP/PIN Scam", "Phishing Link", "UPI Fraud", "QR Code Scam", "Fake Bank Alert", "Job/Loan Fraud", "Social Engineering", "Other")
    val platforms = listOf("WhatsApp", "SMS/Messages", "Phone Call", "Email", "Telegram", "Instagram", "Facebook", "Google Pay", "Paytm", "PhonePe", "Other")

    if (isSubmitted) {
        // Success screen
        Box(
            modifier = Modifier.fillMaxSize().background(DarkBackground),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(32.dp)
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SafeGreen, modifier = Modifier.size(80.dp))
                Spacer(modifier = Modifier.height(24.dp))
                Text("Report Submitted", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Thank you for reporting. This helps protect others.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = ShieldGreen.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Next Steps:", fontWeight = FontWeight.SemiBold, color = ShieldGreen)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("📞 Call Cyber Crime Helpline: 1930", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("🌐 File FIR at cybercrime.gov.in", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("🏦 Notify your bank immediately", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onBack,
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Report Fraud", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Help us track and prevent scams", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // Scam Type Dropdown
        item {
            ExposedDropdownMenuBox(
                expanded = expandedScamType,
                onExpandedChange = { expandedScamType = it }
            ) {
                OutlinedTextField(
                    value = scamType,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Type of Scam", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null, tint = TextMuted) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedScamType) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                        focusedLabelColor = ShieldGreen
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expandedScamType,
                    onDismissRequest = { expandedScamType = false },
                    containerColor = DarkCard
                ) {
                    scamTypes.forEach { type ->
                        DropdownMenuItem(
                            text = { Text(type, color = TextPrimary) },
                            onClick = { scamType = type; expandedScamType = false }
                        )
                    }
                }
            }
        }

        // Platform Dropdown
        item {
            ExposedDropdownMenuBox(
                expanded = expandedPlatform,
                onExpandedChange = { expandedPlatform = it }
            ) {
                OutlinedTextField(
                    value = platform,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Platform/App", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = TextMuted) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedPlatform) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                        focusedLabelColor = ShieldGreen
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expandedPlatform,
                    onDismissRequest = { expandedPlatform = false },
                    containerColor = DarkCard
                ) {
                    platforms.forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p, color = TextPrimary) },
                            onClick = { platform = p; expandedPlatform = false }
                        )
                    }
                }
            }
        }

        // Scammer Info
        item {
            OutlinedTextField(
                value = scammerInfo,
                onValueChange = { scammerInfo = it },
                label = { Text("Scammer Details (phone, UPI ID, link)", color = TextMuted) },
                leadingIcon = { Icon(Icons.Filled.PersonOff, contentDescription = null, tint = TextMuted) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                    cursorColor = TealAccent, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                    focusedLabelColor = ShieldGreen
                ),
                shape = RoundedCornerShape(12.dp),
                maxLines = 2
            )
        }

        // Amount Lost
        item {
            OutlinedTextField(
                value = amountLost,
                onValueChange = { amountLost = it },
                label = { Text("Amount Lost (₹) — if any", color = TextMuted) },
                leadingIcon = { Icon(Icons.Filled.CurrencyRupee, contentDescription = null, tint = TextMuted) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                    cursorColor = TealAccent, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                    focusedLabelColor = ShieldGreen
                ),
                shape = RoundedCornerShape(12.dp),
                singleLine = true
            )
        }

        // Description
        item {
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Describe what happened", color = TextMuted) },
                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, tint = TextMuted) },
                modifier = Modifier.fillMaxWidth().height(120.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                    cursorColor = TealAccent, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                    focusedLabelColor = ShieldGreen
                ),
                shape = RoundedCornerShape(12.dp),
                maxLines = 5
            )
        }

        // Submit Button
        item {
            Button(
                onClick = { isSubmitted = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                shape = RoundedCornerShape(12.dp),
                enabled = scamType.isNotBlank() && description.isNotBlank()
            ) {
                Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Submit Fraud Report", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        // Privacy note
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Your report stays private and is stored locally on your device.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        }
    }
}
