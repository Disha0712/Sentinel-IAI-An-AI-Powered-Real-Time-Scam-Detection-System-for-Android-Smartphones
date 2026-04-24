package com.example.minorproject.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.minorproject.data.model.TrustedContact
import com.example.minorproject.ui.theme.*

@Composable
fun TrustedContactsScreen(
    onBack: () -> Unit = {}
) {
    val contacts = remember {
        mutableStateListOf(
            TrustedContact(id = "1", name = "Mom", phone = "+91 98765 43210", relationship = "Family", isEmergencyContact = true),
            TrustedContact(id = "2", name = "Dad", phone = "+91 98765 43211", relationship = "Family", isEmergencyContact = true),
            TrustedContact(id = "3", name = "Best Friend", phone = "+91 91234 56789", relationship = "Friend", isEmergencyContact = false)
        )
    }

    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Trusted Contacts", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("${contacts.size} contacts saved", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // SOS Banner
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.1f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, DangerRed.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = DangerRed, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("SOS Emergency Alert", fontWeight = FontWeight.Bold, color = DangerRed)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "In case of an active scam or threat, instantly alert your trusted contacts with your situation details.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { /* SOS action - send alert to emergency contacts */ },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send SOS Alert", fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }

        // Info card
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = ShieldGreen.copy(alpha = 0.1f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Trusted contacts can receive scam alerts, help verify suspicious messages, and be notified in emergencies.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Emergency Contacts
        val emergencyContacts = contacts.filter { it.isEmergencyContact }
        if (emergencyContacts.isNotEmpty()) {
            item {
                Text("Emergency Contacts", fontWeight = FontWeight.SemiBold, color = DangerRed, style = MaterialTheme.typography.titleMedium)
            }
            items(emergencyContacts) { contact ->
                TrustedContactCard(contact, onToggleEmergency = { isEmergency ->
                    val idx = contacts.indexOfFirst { it.id == contact.id }
                    if (idx >= 0) contacts[idx] = contacts[idx].copy(isEmergencyContact = isEmergency)
                }, onDelete = {
                    contacts.removeAll { it.id == contact.id }
                })
            }
        }

        // Other contacts
        val otherContacts = contacts.filter { !it.isEmergencyContact }
        if (otherContacts.isNotEmpty()) {
            item {
                Text("Other Contacts", fontWeight = FontWeight.SemiBold, color = TextSecondary, style = MaterialTheme.typography.titleMedium)
            }
            items(otherContacts) { contact ->
                TrustedContactCard(contact, onToggleEmergency = { isEmergency ->
                    val idx = contacts.indexOfFirst { it.id == contact.id }
                    if (idx >= 0) contacts[idx] = contacts[idx].copy(isEmergencyContact = isEmergency)
                }, onDelete = {
                    contacts.removeAll { it.id == contact.id }
                })
            }
        }

        // Add Contact Button
        item {
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Trusted Contact", fontWeight = FontWeight.SemiBold)
            }
        }

        // Helpline Info
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Emergency Helplines", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(modifier = Modifier.height(12.dp))
                    HelplineRow("📞", "Cyber Crime Helpline", "1930")
                    HelplineRow("🌐", "Report Online", "cybercrime.gov.in")
                    HelplineRow("🏦", "RBI Helpline", "14440")
                    HelplineRow("🚔", "Women Helpline", "181")
                }
            }
        }
    }

    // Add Contact Dialog
    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, phone, relationship ->
                contacts.add(TrustedContact(name = name, phone = phone, relationship = relationship))
                showAddDialog = false
            }
        )
    }
}

@Composable
fun TrustedContactCard(
    contact: TrustedContact,
    onToggleEmergency: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (contact.isEmergencyContact) DangerRed.copy(alpha = 0.2f) else DarkCardBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (contact.isEmergencyContact) DangerRed.copy(alpha = 0.15f)
                        else ShieldGreen.copy(alpha = 0.15f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    contact.name.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    color = if (contact.isEmergencyContact) DangerRed else ShieldGreen,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(contact.name, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    if (contact.isEmergencyContact) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = DangerRed.copy(alpha = 0.15f)
                        ) {
                            Text("SOS", modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = DangerRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(contact.phone, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text(contact.relationship, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            // Emergency toggle
            IconButton(onClick = { onToggleEmergency(!contact.isEmergencyContact) }) {
                Icon(
                    if (contact.isEmergencyContact) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = "Toggle emergency",
                    tint = if (contact.isEmergencyContact) WarningOrange else TextMuted
                )
            }

            // Delete
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = DangerRed.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun HelplineRow(emoji: String, name: String, number: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(emoji, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = TextPrimary)
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = ShieldGreen.copy(alpha = 0.15f)
        ) {
            Text(number, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = ShieldGreen, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddContactDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("Family") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCard,
        title = { Text("Add Trusted Contact", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name", color = TextMuted) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                        cursorColor = TealAccent, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                        focusedLabelColor = ShieldGreen
                    ),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number", color = TextMuted) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                        cursorColor = TealAccent, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                        focusedLabelColor = ShieldGreen
                    ),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Family", "Friend", "Colleague").forEach { rel ->
                        FilterChip(
                            onClick = { relationship = rel },
                            label = { Text(rel, style = MaterialTheme.typography.labelMedium) },
                            selected = relationship == rel,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = SurfaceVariant,
                                selectedContainerColor = ShieldGreen.copy(alpha = 0.2f),
                                labelColor = TextSecondary,
                                selectedLabelColor = TealAccent
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank() && phone.isNotBlank()) onAdd(name, phone, relationship) },
                colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Add Contact") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}
