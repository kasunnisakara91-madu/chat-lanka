package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.prefs.StoredSession
import com.example.data.remote.CallDto
import com.example.data.remote.ConversationDto
import com.example.data.remote.GroupDto
import com.example.data.remote.StatusDto
import com.example.ui.components.ChatLankaLogoMark
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*

enum class HomeTab(val label: String) {
    CHATS("Chats"),
    STATUS("Status"),
    CALLS("Calls"),
    GROUPS("Groups"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    session: StoredSession,
    socketConnected: Boolean,
    conversations: List<ConversationDto>,
    groups: List<GroupDto>,
    statuses: List<StatusDto>,
    calls: List<CallDto>,
    onOpenSearch: () -> Unit,
    onOpenNewChat: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenConversation: (ConversationDto) -> Unit,
    onOpenGroupDetail: (String) -> Unit,
    onCreateGroupClick: () -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleArchive: (String) -> Unit,
    onClearChat: (String) -> Unit,
    onLoadConversations: (Boolean) -> Unit,
    onPostTextStatus: (String, String) -> Unit,
    onPostImageStatus: (android.net.Uri, String) -> Unit,
    onViewStatus: (String) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onStartCall: (String, String, Boolean) -> Unit,
    onRefreshAll: () -> Unit,
) {
    var selectedTab by remember { mutableStateOf(HomeTab.CHATS) }
    var showArchived by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var chatContextTarget by remember { mutableStateOf<ConversationDto?>(null) }

    if (chatContextTarget != null) {
        val target = chatContextTarget!!
        AlertDialog(
            onDismissRequest = { chatContextTarget = null },
            containerColor = NavySecondary,
            title = { Text("Conversation Options", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { onTogglePin(target.id); chatContextTarget = null }) {
                        Icon(Icons.Filled.PushPin, contentDescription = null, tint = AccentBlue)
                        Spacer(Modifier.width(10.dp))
                        Text(if (target.isPinned) "Unpin Conversation" else "Pin Conversation", color = TextPrimary)
                    }
                    TextButton(onClick = { onToggleMute(target.id); chatContextTarget = null }) {
                        Icon(Icons.Filled.NotificationsOff, contentDescription = null, tint = AccentBlue)
                        Spacer(Modifier.width(10.dp))
                        Text(if (target.isMuted) "Unmute Notifications" else "Mute Notifications", color = TextPrimary)
                    }
                    TextButton(onClick = { onToggleArchive(target.id); chatContextTarget = null }) {
                        Icon(Icons.Filled.Archive, contentDescription = null, tint = AccentBlue)
                        Spacer(Modifier.width(10.dp))
                        Text(if (target.isArchived) "Unarchive Chat" else "Archive Chat", color = TextPrimary)
                    }
                    TextButton(onClick = { onClearChat(target.id); chatContextTarget = null }) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = ErrorCoral)
                        Spacer(Modifier.width(10.dp))
                        Text("Clear Messages", color = ErrorCoral)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { chatContextTarget = null }) { Text("Close", color = TextSecondary) }
            },
        )
    }

    Scaffold(
        containerColor = NavyPrimary,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(modifier = Modifier.background(NavySecondary)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = NavySecondary),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ChatLankaLogoMark(size = 30.dp)
                            Column {
                                Text("CHAT LANKA", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (socketConnected) OnlineGreen else WarningAmber)
                                    )
                                    Text(
                                        text = if (socketConnected) "Connected" else "Reconnecting...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenSearch, modifier = Modifier.testTag("home_search_button")) {
                            Icon(Icons.Filled.Search, contentDescription = "Search users", tint = TextPrimary)
                        }
                        IconButton(onClick = onOpenNewChat, modifier = Modifier.testTag("home_new_chat_button")) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = "New chat", tint = TextPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .clickable { onOpenProfile() }
                                .testTag("home_profile_avatar"),
                        ) {
                            UserAvatar(
                                imageUrl = session.profilePicture,
                                displayName = session.displayName,
                                size = 34.dp,
                                showOnlineDot = false,
                            )
                        }
                        Box {
                            IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.testTag("home_more_menu")) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More options", tint = TextPrimary)
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                containerColor = NavySecondary,
                            ) {
                                DropdownMenuItem(
                                    text = { Text("New Group", color = TextPrimary) },
                                    leadingIcon = { Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = AccentBlue) },
                                    onClick = { showMoreMenu = false; onCreateGroupClick() },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (showArchived) "Show Active Chats" else "Archived Chats", color = TextPrimary) },
                                    leadingIcon = { Icon(Icons.Filled.Archive, contentDescription = null, tint = AccentBlue) },
                                    onClick = {
                                        showMoreMenu = false
                                        showArchived = !showArchived
                                        onLoadConversations(showArchived)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Refresh", color = TextPrimary) },
                                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, tint = AccentBlue) },
                                    onClick = { showMoreMenu = false; onRefreshAll() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Profile & Privacy", color = TextPrimary) },
                                    leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null, tint = AccentBlue) },
                                    onClick = { showMoreMenu = false; onOpenProfile() },
                                )
                            }
                        }
                    },
                )

                TabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    containerColor = NavySecondary,
                    contentColor = PrimaryBlue,
                ) {
                    HomeTab.entries.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            modifier = Modifier.testTag("home_tab_${tab.name.lowercase()}"),
                            text = {
                                Text(
                                    text = tab.label,
                                    color = if (selectedTab == tab) AccentBlue else TextSecondary,
                                    fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (selectedTab) {
                        HomeTab.GROUPS -> onCreateGroupClick()
                        else -> onOpenNewChat()
                    }
                },
                containerColor = PrimaryBlue,
                contentColor = TextPrimary,
                modifier = Modifier.testTag("home_fab"),
            ) {
                Icon(
                    imageVector = if (selectedTab == HomeTab.GROUPS) Icons.Filled.GroupAdd else Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Start new conversation",
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                HomeTab.CHATS -> ChatsTabContent(
                    myUserId = session.userId,
                    conversations = conversations,
                    showArchived = showArchived,
                    onOpenConversation = onOpenConversation,
                    onLongPressConversation = { chatContextTarget = it },
                    onStartNewChat = onOpenNewChat,
                )
                HomeTab.STATUS -> StatusTabContent(
                    statuses = statuses,
                    onPostTextStatus = onPostTextStatus,
                    onPostImageStatus = onPostImageStatus,
                    onViewStatus = onViewStatus,
                    onDeleteStatus = onDeleteStatus,
                )
                HomeTab.CALLS -> CallsTabContent(
                    calls = calls,
                    onStartCall = onStartCall,
                )
                HomeTab.GROUPS -> GroupsTabContent(
                    groups = groups,
                    conversations = conversations,
                    onOpenGroupConversation = { conv -> onOpenConversation(conv) },
                    onOpenGroupDetail = onOpenGroupDetail,
                    onCreateGroupClick = onCreateGroupClick,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatsTabContent(
    myUserId: String,
    conversations: List<ConversationDto>,
    showArchived: Boolean,
    onOpenConversation: (ConversationDto) -> Unit,
    onLongPressConversation: (ConversationDto) -> Unit,
    onStartNewChat: () -> Unit,
) {
    if (conversations.isEmpty()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_chats),
                contentDescription = "No conversations yet",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(220.dp)
                    .height(165.dp)
                    .clip(RoundedCornerShape(20.dp)),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (showArchived) "No archived chats" else "Start a private E2EE chat",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Search registered CHAT LANKA users by phone number or username.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onStartNewChat, modifier = Modifier.testTag("empty_start_chat_button")) {
                Text("Find Users")
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(conversations, key = { it.id }) { conv ->
            val peer = conv.participants.firstOrNull { it.resolvedId() != myUserId }
            val title = if (conv.type == "group") conv.group?.name ?: "Group Chat" else peer?.displayName ?: "CHAT LANKA User"
            val avatar = if (conv.type == "group") conv.group?.avatarUrl.orEmpty() else peer?.profilePicture.orEmpty()
            val isOnline = conv.type == "private" && (peer?.isOnline == true)
            val preview = when {
                conv.lastMessage == null -> "Tap to start chatting"
                conv.lastMessage.deletedForAll -> "Message deleted"
                conv.lastMessage.messageType == "voice" -> "Voice message"
                conv.lastMessage.messageType == "image" -> "Photo"
                conv.lastMessage.messageType == "video" -> "Video"
                conv.lastMessage.messageType == "document" -> conv.lastMessage.fileName.ifBlank { "Document" }
                conv.type == "private" -> "Encrypted message"
                else -> conv.lastMessage.groupText.ifBlank { "New message" }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onOpenConversation(conv) },
                        onLongClick = { onLongPressConversation(conv) },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("conversation_row_${conv.id}"),
            ) {
                UserAvatar(imageUrl = avatar, displayName = title, size = 52.dp, isOnline = isOnline)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (conv.type == "private") {
                            Icon(Icons.Filled.Lock, contentDescription = "E2EE", tint = OnlineGreen, modifier = Modifier.size(13.dp))
                        }
                        if (conv.isPinned) {
                            Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = AccentBlue, modifier = Modifier.size(14.dp))
                        }
                        if (conv.isMuted) {
                            Icon(Icons.Filled.NotificationsOff, contentDescription = "Muted", tint = TextSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = formatShortTime(conv.lastMessageAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (conv.unreadCount > 0) AccentBlue else TextSecondary,
                    )
                    if (conv.unreadCount > 0) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                .clip(CircleShape)
                                .background(PrimaryBlue)
                                .padding(horizontal = 6.dp),
                        ) {
                            Text(
                                text = conv.unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = NavySecondary, thickness = 1.dp, modifier = Modifier.padding(start = 82.dp))
        }
    }
}

@Composable
private fun GroupsTabContent(
    groups: List<GroupDto>,
    conversations: List<ConversationDto>,
    onOpenGroupConversation: (ConversationDto) -> Unit,
    onOpenGroupDetail: (String) -> Unit,
    onCreateGroupClick: () -> Unit,
) {
    if (groups.isEmpty()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
        ) {
            Icon(Icons.Filled.Groups, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(12.dp))
            Text("No Groups Yet", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text("Create a group to collaborate with multiple CHAT LANKA contacts.", color = TextSecondary)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onCreateGroupClick, modifier = Modifier.testTag("empty_create_group_button")) {
                Text("Create Group")
            }
        }
        return
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(groups, key = { it.resolvedId() }) { group ->
            Card(
                colors = CardDefaults.cardColors(containerColor = NavySecondary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, NavyBorder, RoundedCornerShape(16.dp))
                    .clickable {
                        val conv = conversations.firstOrNull { it.id == group.conversationId }
                        if (conv != null) onOpenGroupConversation(conv) else onOpenGroupDetail(group.resolvedId())
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp),
                ) {
                    UserAvatar(imageUrl = group.avatarUrl, displayName = group.name, size = 48.dp, showOnlineDot = false)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(group.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        if (group.description.isNotBlank()) {
                            Text(group.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = { onOpenGroupDetail(group.resolvedId()) }) {
                        Icon(Icons.Filled.Info, contentDescription = "Group settings", tint = AccentBlue)
                    }
                }
            }
        }
    }
}

fun formatShortTime(iso: String): String {
    if (iso.length < 16) return ""
    return iso.substring(11, 16)
}
