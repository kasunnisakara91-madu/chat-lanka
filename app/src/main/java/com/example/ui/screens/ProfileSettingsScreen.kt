package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.prefs.StoredSession
import com.example.data.remote.BlockedUserDto
import com.example.data.remote.PrivacySettingsDto
import com.example.ui.components.ServerConfigDialog
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsScreen(
    session: StoredSession,
    e2eeFingerprint: String,
    blockedUsers: List<BlockedUserDto>,
    serverTestMessage: String?,
    statusMessage: String?,
    onBack: () -> Unit,
    onUpdateProfile: (String, String, String, PrivacySettingsDto) -> Unit,
    onUploadAvatar: (Uri) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onUnblockUser: (String) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: (String) -> Unit,
) {
    var displayName by remember(session.displayName) { mutableStateOf(session.displayName) }
    var username by remember(session.username) { mutableStateOf(session.username) }
    var about by remember(session.about) { mutableStateOf(session.about) }
    var phonePrivacy by remember { mutableStateOf("contacts") }
    var onlinePrivacy by remember { mutableStateOf("everyone") }
    var showServerDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onUploadAvatar(uri)
    }

    if (showServerDialog) {
        ServerConfigDialog(
            currentUrl = session.serverUrl,
            statusMessage = serverTestMessage,
            onDismiss = { showServerDialog = false },
            onSaveAndTest = onSaveServerUrl,
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = NavySecondary,
            title = { Text("Delete Account Permanently?", color = ErrorCoral) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter your password to permanently erase your CHAT LANKA account and keys.", color = TextSecondary)
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral),
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount(deletePassword)
                    },
                ) { Text("Delete Forever") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }

    Scaffold(
        containerColor = NavyPrimary,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NavySecondary),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                title = { Text("Profile & Security", color = TextPrimary) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(
                    modifier = Modifier.clickable {
                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    UserAvatar(session.profilePicture, session.displayName, size = 72.dp, showOnlineDot = false)
                }
                Column {
                    Text(session.displayName, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(session.phoneNumber.ifBlank { "@${session.username}" }, color = AccentBlue)
                    Text("Tap photo to update avatar", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(statusMessage, color = OnlineGreen, style = MaterialTheme.typography.labelMedium)
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_display_name"),
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_username"),
            )
            OutlinedTextField(
                value = about,
                onValueChange = { about = it },
                label = { Text("About") },
                modifier = Modifier.fillMaxWidth().testTag("profile_about"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        phonePrivacy = when (phonePrivacy) {
                            "everyone" -> "contacts"
                            "contacts" -> "nobody"
                            else -> "everyone"
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Phone: $phonePrivacy", color = TextPrimary)
                }
                OutlinedButton(
                    onClick = {
                        onlinePrivacy = if (onlinePrivacy == "everyone") "nobody" else "everyone"
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Online: $onlinePrivacy", color = TextPrimary)
                }
            }

            Button(
                onClick = {
                    onUpdateProfile(
                        displayName,
                        username,
                        about,
                        PrivacySettingsDto(
                            phoneVisibility = phonePrivacy,
                            onlineVisibility = onlinePrivacy,
                            lastSeenVisibility = onlinePrivacy,
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_profile_button"),
            ) {
                Text("Save Profile & Privacy", fontWeight = FontWeight.Bold)
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = NavySecondary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, NavyBorder, RoundedCornerShape(16.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = OnlineGreen)
                        Text("E2EE Device Key Fingerprint", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    Text(e2eeFingerprint, style = MaterialTheme.typography.labelSmall, color = AccentBlue)
                    Text(
                        "Private chat messages are encrypted on-device (ECDH P-256 + HKDF-SHA256 + AES-256-GCM). Single-device key storage: server metadata (participants, timestamps, media sizes) remains visible for routing.",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                }
            }

            if (blockedUsers.isNotEmpty()) {
                Text("Blocked Users", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                blockedUsers.forEach { b ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, NavyBorder, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                    ) {
                        Text(b.user.displayName, color = TextPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onUnblockUser(b.user.resolvedId()) }) {
                            Text("Unblock", color = AccentBlue)
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showServerDialog = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Filled.Cloud, contentDescription = null, tint = AccentBlue)
                Spacer(Modifier.width(8.dp))
                Text("Backend Server: ${session.serverUrl}", color = TextPrimary)
            }

            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("logout_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = AccentBlue)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", color = TextPrimary)
            }

            TextButton(
                onClick = { showDeleteDialog = true },
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("delete_account_button"),
            ) {
                Text("Delete My Account", color = ErrorCoral)
            }
        }
    }
}
