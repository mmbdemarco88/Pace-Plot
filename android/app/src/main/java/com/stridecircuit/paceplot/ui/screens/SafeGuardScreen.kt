package com.stridecircuit.paceplot.ui.screens

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stridecircuit.paceplot.data.local.EmergencyContactEntity
import com.stridecircuit.paceplot.domain.BeaconState
import com.stridecircuit.paceplot.ui.components.HoldActionButton
import com.stridecircuit.paceplot.ui.theme.CrimsonSos
import com.stridecircuit.paceplot.ui.theme.EmeraldSafe
import com.stridecircuit.paceplot.ui.theme.Obsidian900
import com.stridecircuit.paceplot.ui.theme.Terracotta

@Composable
fun SafeGuardScreen(
    beaconState: BeaconState,
    contacts: List<EmergencyContactEntity>,
    onToggleBeacon: (Boolean) -> Unit,
    onToggleImmobility: (Boolean) -> Unit,
    onShareBeaconLink: (String) -> Unit,
    onTriggerSos: () -> Unit,
    onCancelSos: () -> Unit,
    onAddContact: (name: String, phone: String, role: String) -> Unit,
    onDeleteContact: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showManualAddDialog by remember { mutableStateOf(false) }

    // Zero-permission Android system Contact Phone Picker (grants temporary read URI to chosen row only)
    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val contactUri = result.data?.data ?: return@rememberLauncherForActivityResult
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            runCatching {
                context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        val pickedName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                        val pickedPhone = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                        if (pickedName.isNotBlank() && pickedPhone.isNotBlank()) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAddContact(pickedName, pickedPhone, "Guardian")
                        }
                    }
                }
            }
        }
    }

    if (showManualAddDialog) {
        AddManualContactDialog(
            onDismiss = { showManualAddDialog = false },
            onConfirm = { name, phone, role ->
                onAddContact(name, phone, role)
                showManualAddDialog = false
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Stride SafeGuard™", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Live GPS family beacon, accelerometer immobility watch, and protected SOS dispatch.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Active SOS Countdown / Dispatched Emergency Alert Banner
        if (beaconState.isSosCountdownActive || beaconState.sosDispatched) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CrimsonSos),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (beaconState.sosDispatched) {
                                "SOS EMERGENCY ALERT DISPATCHED"
                            } else {
                                "SOS COUNTDOWN: ${beaconState.sosSecondsRemaining}s"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        text = if (beaconState.sosDispatched) {
                            "Your GPS coordinates and live SafeGuard beacon have been sent to your emergency contacts."
                        } else {
                            "Tap Cancel if you are safe. Otherwise your GPS coordinates will be sent automatically via SMS."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                    Button(
                        onClick = onCancelSos,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = CrimsonSos),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("I'm Safe — Cancel Alert", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Radar Shield Hero Card
        RadarShieldHeroCard(
            beaconState = beaconState,
            contactCount = contacts.size,
            onToggleBeacon = onToggleBeacon,
            onToggleImmobility = onToggleImmobility,
            onShareBeaconLink = onShareBeaconLink,
            onTriggerSos = onTriggerSos
        )

        // Emergency Contacts Header + 1-Tap Contact Picker Actions
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Text("Safety Guardians (${contacts.size})", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (contacts.isEmpty()) {
                        "Add at least 1 trusted contact for live links & SOS"
                    } else {
                        "Notified during live beacon sharing or SOS alerts"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = {
                    val pickIntent = Intent(
                        Intent.ACTION_PICK,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                    )
                    runCatching {
                        contactPickerLauncher.launch(pickIntent)
                    }.onFailure {
                        showManualAddDialog = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Contact", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { showManualAddDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Manual")
            }
        }

        if (contacts.isEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = null,
                        tint = EmeraldSafe,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Tap Import Contact to pick a trusted family member or running partner in one tap — no contacts permission required.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            contacts.forEach { contact ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = EmeraldSafe.copy(alpha = 0.16f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = EmeraldSafe,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    contact.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${contact.phone} • ${contact.role}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteContact(contact.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Contact", tint = CrimsonSos)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun RadarShieldHeroCard(
    beaconState: BeaconState,
    contactCount: Int,
    onToggleBeacon: (Boolean) -> Unit,
    onToggleImmobility: (Boolean) -> Unit,
    onShareBeaconLink: (String) -> Unit,
    onTriggerSos: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "safeguard_radar")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (beaconState.isBeaconActive) 1.24f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shield_scale"
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (beaconState.isBeaconActive) Obsidian900 else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (beaconState.isBeaconActive) EmeraldSafe else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(
                                    if (beaconState.isBeaconActive) EmeraldSafe.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                                )
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (beaconState.isBeaconActive) EmeraldSafe else MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = if (beaconState.isBeaconActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (beaconState.isBeaconActive) "SHIELD ACTIVE" else "Live Family Beacon",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (beaconState.isBeaconActive) EmeraldSafe else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Session ${beaconState.sessionId} • $contactCount ${if (contactCount == 1) "guardian" else "guardians"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (beaconState.isBeaconActive) Color.White.copy(alpha = 0.76f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Switch(
                    checked = beaconState.isBeaconActive,
                    onCheckedChange = onToggleBeacon
                )
            }

            // Telemetry Status Pill Row
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (beaconState.isBeaconActive) Color.White.copy(alpha = 0.06f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.BatteryChargingFull,
                        contentDescription = null,
                        tint = EmeraldSafe,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Battery ${beaconState.batteryPct}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (beaconState.isBeaconActive) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = beaconState.etaText,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldSafe,
                    fontWeight = FontWeight.Bold
                )
            }

            // Immobility Watch Switch
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Immobility Watch (> 3 min stop)",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (beaconState.isBeaconActive) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Monitors accelerometer & GPS for unexpected mid-run stops",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (beaconState.isBeaconActive) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = beaconState.isImmobilityMonitorEnabled,
                    onCheckedChange = onToggleImmobility
                )
            }

            // Primary CTA: Share Live Tracking Link + Press-and-Hold SOS
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { onShareBeaconLink(beaconState.shareUrl) },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSafe, contentColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Live Link", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                HoldActionButton(
                    label = "Hold for SOS",
                    holdingLabel = "Keep Holding...",
                    icon = Icons.Default.Warning,
                    containerColor = CrimsonSos,
                    onHoldComplete = onTriggerSos,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                )
            }
        }
    }
}

@Composable
private fun AddManualContactDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, role: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Family") }
    val roles = listOf("Family", "Partner", "Run Club", "Coach")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Safety Guardian") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Contact Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Mobile Phone Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    roles.forEach { option ->
                        FilterChip(
                            selected = role == option,
                            onClick = { role = option },
                            label = { Text(option, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && phone.isNotBlank()) {
                        onConfirm(name.trim(), phone.trim(), role)
                    }
                },
                enabled = name.isNotBlank() && phone.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta)
            ) {
                Text("Save Contact")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
