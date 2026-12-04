package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.CallDto
import com.example.data.remote.StatusDto
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*

@Composable
fun StatusTabContent(
    statuses: List<StatusDto>,
    onPostTextStatus: (String, String) -> Unit,
    onPostImageStatus: (Uri, String) -> Unit,
    onViewStatus: (String) -> Unit,
    onDeleteStatus: (String) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusDto?>(null) }
    var textStatusInput by remember { mutableStateOf("") }
    var selectedColorHex by remember { mutableStateOf("#0D2038") }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onPostImageStatus(uri, "Shared on CHAT LANKA")
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = NavySecondary,
            title = { Text("Create 24h Status", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = textStatusInput,
                        onValueChange = { textStatusInput = it },
                        label = { Text("What's on your mind?") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("status_text_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("#0D2038", "#168BFF", "#0B5D4E", "#4A1E6D").forEach { hex ->
                            val parsed = Color(android.graphics.Color.parseColor(hex))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(parsed)
                                    .border(
                                        width = if (selectedColorHex == hex) 2.5.dp else 1.dp,
                                        color = if (selectedColorHex == hex) TextPrimary else NavyBorder,
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedColorHex = hex },
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showCreateDialog = false
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Photo Instead")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (textStatusInput.isNotBlank()) {
                            onPostTextStatus(textStatusInput, selectedColorHex)
                            textStatusInput = ""
                            showCreateDialog = false
                        }
                    },
                    modifier = Modifier.testTag("post_status_button"),
                ) {
                    Text("Post Status")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }

    if (viewingStatus != null) {
        val st = viewingStatus!!
        val bg = runCatching { Color(android.graphics.Color.parseColor(st.backgroundColor)) }.getOrDefault(NavySecondary)
        AlertDialog(
            onDismissRequest = { viewingStatus = null },
            containerColor = bg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    UserAvatar(st.user.profilePicture, st.user.displayName, size = 36.dp, showOnlineDot = false)
                    Column {
                        Text(st.user.displayName, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                        Text("${st.viewsCount} views • Expires in 24h", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (st.mediaUrl.isNotBlank()) {
                        AsyncImage(
                            model = st.mediaUrl,
                            contentDescription = "Status media",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    if (st.textContent.isNotBlank()) {
                        Text(st.textContent, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    }
                    if (st.caption.isNotBlank()) {
                        Text(st.caption, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (st.isMine) {
                        TextButton(onClick = { onDeleteStatus(st.id); viewingStatus = null }) {
                            Text("Delete", color = ErrorCoral)
                        }
                    }
                    Button(onClick = { viewingStatus = null }) { Text("Close") }
                }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.weight(1f).height(48.dp).testTag("create_text_status_button"),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Text Status")
            }
            OutlinedButton(
                onClick = {
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("create_photo_status_button"),
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = AccentBlue)
                Spacer(Modifier.width(8.dp))
                Text("Photo Status", color = TextPrimary)
            }
        }

        if (statuses.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
                Text("No active 24-hour statuses from your contacts yet.", color = TextSecondary)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(statuses, key = { it.id }) { st ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NavySecondary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (st.hasViewed) NavyBorder else AccentBlue, RoundedCornerShape(16.dp))
                            .clickable {
                                onViewStatus(st.id)
                                viewingStatus = st
                            },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                            UserAvatar(st.user.profilePicture, st.user.displayName, size = 48.dp, showOnlineDot = false)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (st.isMine) "My Status (${st.user.displayName})" else st.user.displayName,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = st.textContent.ifBlank { st.caption.ifBlank { "${st.type.uppercase()} story" } },
                                    color = TextSecondary,
                                    maxLines = 1,
                                )
                            }
                            Text("${st.viewsCount} views", style = MaterialTheme.typography.labelSmall, color = AccentBlue)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CallsTabContent(
    calls: List<CallDto>,
    onStartCall: (String, String, Boolean) -> Unit,
) {
    if (calls.isEmpty()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Call, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(56.dp))
                Text("No Call History", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text("Start a voice or video call from any private chat.", color = TextSecondary)
            }
        }
        return
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(calls, key = { it.id }) { call ->
            val peer = if (call.direction == "outgoing") call.callees.firstOrNull() ?: call.caller else call.caller
            Card(
                colors = CardDefaults.cardColors(containerColor = NavySecondary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, NavyBorder, RoundedCornerShape(16.dp)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                    UserAvatar(peer.profilePicture, peer.displayName, size = 46.dp, showOnlineDot = false)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(peer.displayName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${call.direction.replaceFirstChar { it.uppercase() }} • ${call.status} • ${call.durationSeconds}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (call.status == "missed" || call.status == "rejected") ErrorCoral else TextSecondary,
                        )
                    }
                    IconButton(onClick = { onStartCall(peer.resolvedId(), peer.displayName, call.callType == "video") }) {
                        Icon(
                            imageVector = if (call.callType == "video") Icons.Filled.Videocam else Icons.Filled.Call,
                            contentDescription = "Call back",
                            tint = AccentBlue,
                        )
                    }
                }
            }
        }
    }
}
