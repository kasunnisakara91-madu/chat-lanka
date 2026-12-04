package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.ContactDto
import com.example.data.remote.GroupDetailDto
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupScreen(
    contacts: List<ContactDto>,
    onBack: () -> Unit,
    onCreateGroup: (String, String, List<String>) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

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
                title = { Text("Create Group", color = TextPrimary) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Group Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("group_name_input"),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (Optional)") },
                modifier = Modifier.fillMaxWidth().testTag("group_desc_input"),
            )
            Text("Select Members (${selectedIds.size} selected)", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(contacts, key = { it.id }) { contact ->
                    val uid = contact.user.resolvedId()
                    val picked = selectedIds.contains(uid)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (picked) PrimaryBlue else NavyBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                selectedIds = if (picked) selectedIds - uid else selectedIds + uid
                            }
                            .padding(12.dp),
                    ) {
                        UserAvatar(contact.user.profilePicture, contact.user.displayName, size = 42.dp, showOnlineDot = false)
                        Spacer(Modifier.width(12.dp))
                        Text(contact.user.displayName, color = TextPrimary, modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = if (picked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = "Select member",
                            tint = if (picked) AccentBlue else TextSecondary,
                        )
                    }
                }
            }
            Button(
                enabled = name.isNotBlank(),
                onClick = { onCreateGroup(name, description, selectedIds.toList()) },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("create_group_submit"),
            ) {
                Text("Create CHAT LANKA Group", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(
    detail: GroupDetailDto?,
    onBack: () -> Unit,
    onLeaveGroup: (String) -> Unit,
) {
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
                title = { Text(detail?.name ?: "Group Info", color = TextPrimary) },
            )
        },
    ) { innerPadding ->
        if (detail == null) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                CircularProgressIndicator(color = AccentBlue)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = NavySecondary),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, NavyBorder, RoundedCornerShape(18.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(detail.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    if (detail.description.isNotBlank()) {
                        Text(detail.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    Text(
                        text = "Only admins can message: ${if (detail.settings.onlyAdminsCanMessage) "Yes" else "No"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AccentBlue,
                    )
                }
            }

            Text("Participants (${detail.members.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(detail.members, key = { it.user.resolvedId() }) { member ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, NavyBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    ) {
                        UserAvatar(member.user.profilePicture, member.user.displayName, size = 44.dp, isOnline = member.user.isOnline)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(member.user.displayName, color = TextPrimary, fontWeight = FontWeight.Medium)
                            Text("@${member.user.username}", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        }
                        if (member.role == "admin") {
                            AssistChip(
                                onClick = {},
                                label = { Text("Admin") },
                                leadingIcon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = AccentBlue) },
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { onLeaveGroup(detail.id) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCoral),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("leave_group_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Leave Group")
            }
        }
    }
}
