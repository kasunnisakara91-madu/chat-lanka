package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.remote.ContactDto
import com.example.data.remote.UserDto
import com.example.ui.components.CountryDropdownSelector
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import com.example.ui.viewmodel.SUPPORTED_COUNTRIES

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchContactsScreen(
    searchResults: List<UserDto>,
    contacts: List<ContactDto>,
    statusMessage: String?,
    onBack: () -> Unit,
    onSearch: (String, String) -> Unit,
    onSyncPhoneContacts: () -> Unit,
    onStartChatWithUser: (UserDto) -> Unit,
    onBlockUser: (String) -> Unit,
    onReportUser: (String, String) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selectedCountry by remember { mutableStateOf(SUPPORTED_COUNTRIES.first()) }
    var showContactsRationale by remember { mutableStateOf(false) }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onSyncPhoneContacts() else showContactsRationale = true
    }

    if (showContactsRationale) {
        AlertDialog(
            onDismissRequest = { showContactsRationale = false },
            containerColor = NavySecondary,
            title = { Text("Optional Contacts Permission", color = TextPrimary) },
            text = { Text(stringResource(id = R.string.permission_contacts_rationale), color = TextSecondary) },
            confirmButton = {
                Button(onClick = { showContactsRationale = false }) { Text("OK") }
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
                title = { Text("Find CHAT LANKA Users", color = TextPrimary) },
                actions = {
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) onSyncPhoneContacts()
                            else contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        },
                        modifier = Modifier.testTag("sync_contacts_button"),
                    ) {
                        Icon(Icons.Filled.Contacts, contentDescription = "Sync device contacts", tint = AccentBlue)
                    }
                },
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CountryDropdownSelector(selected = selectedCountry, onSelect = { selectedCountry = it })
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        onSearch(it, selectedCountry.isoCode)
                    },
                    label = { Text("Phone, @username, or name") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier.weight(1f).testTag("user_search_input"),
                )
            }

            Text(
                text = "Only registered CHAT LANKA users can be messaged here.",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )

            if (!statusMessage.isNullOrBlank()) {
                Text(statusMessage, color = AccentBlue, style = MaterialTheme.typography.labelMedium)
            }

            val listToShow = if (query.trim().length >= 2) searchResults else contacts.map { it.user }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(listToShow, key = { it.resolvedId() }) { user ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NavySecondary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, NavyBorder, RoundedCornerShape(16.dp))
                            .clickable { onStartChatWithUser(user) }
                            .testTag("search_user_card_${user.resolvedId()}"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                            UserAvatar(user.profilePicture, user.displayName, size = 48.dp, isOnline = user.isOnline)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = buildString {
                                        append("@${user.username}")
                                        if (!user.phoneNumber.isNullOrBlank()) append(" • ${user.phoneNumber}")
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AccentBlue,
                                )
                            }
                            IconButton(onClick = { onBlockUser(user.resolvedId()) }) {
                                Icon(Icons.Filled.Block, contentDescription = "Block user", tint = ErrorCoral)
                            }
                            IconButton(onClick = { onReportUser(user.resolvedId(), "spam") }) {
                                Icon(Icons.Filled.Flag, contentDescription = "Report user", tint = WarningAmber)
                            }
                        }
                    }
                }
            }
        }
    }
}
