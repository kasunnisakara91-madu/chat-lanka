package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.remote.ConversationDto
import com.example.media.VoiceRecorderPlayer
import com.example.ui.components.E2eeInfoBanner
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import com.example.ui.viewmodel.UiMessage
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    myUserId: String,
    conversation: ConversationDto,
    messages: List<UiMessage>,
    typingUsers: Set<String>,
    pendingQueueCount: Int,
    voiceRecorderPlayer: VoiceRecorderPlayer,
    onBack: () -> Unit,
    onSendText: (String, String?) -> Unit,
    onSendMedia: (Uri, String, String, String) -> Unit,
    onSendVoice: (java.io.File, Long) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onSearchMessages: (String) -> Unit,
    onReactMessage: (String, String) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onDeleteMessage: (String, Boolean) -> Unit,
    onStartVoiceCall: (String, String) -> Unit,
    onStartVideoCall: (String, String) -> Unit,
    onOpenGroupDetail: (String) -> Unit,
    onBlockUser: (String) -> Unit,
    onReportUser: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val peer = conversation.participants.firstOrNull { it.resolvedId() != myUserId }
    val title = if (conversation.type == "group") conversation.group?.name ?: "Group" else peer?.displayName ?: "Chat"
    val avatar = if (conversation.type == "group") conversation.group?.avatarUrl.orEmpty() else peer?.profilePicture.orEmpty()

    var composerText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<UiMessage?>(null) }
    var editingTarget by remember { mutableStateOf<UiMessage?>(null) }
    var selectedMsgForMenu by remember { mutableStateOf<UiMessage?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var showMicRationale by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }

    val playingUrl by voiceRecorderPlayer.playingUrl.collectAsState()
    val isPlaying by voiceRecorderPlayer.isPlaying.collectAsState()
    val playbackProgress by voiceRecorderPlayer.progressFraction.collectAsState()

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            voiceRecorderPlayer.refreshPlaybackProgress()
            delay(200)
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val msgType = if (mime.startsWith("video/")) "video" else "image"
            val name = resolveFileName(context, uri) ?: if (msgType == "video") "video.mp4" else "photo.jpg"
            onSendMedia(uri, msgType, mime, name)
        }
    }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "application/pdf"
            val name = resolveFileName(context, uri) ?: "document.pdf"
            onSendMedia(uri, "document", mime, name)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            voiceRecorderPlayer.startRecording()
            isRecordingVoice = true
        } else {
            showMicRationale = true
        }
    }

    if (showMicRationale) {
        AlertDialog(
            onDismissRequest = { showMicRationale = false },
            containerColor = NavySecondary,
            title = { Text("Microphone Permission", color = TextPrimary) },
            text = { Text(stringResource(id = R.string.permission_mic_rationale), color = TextSecondary) },
            confirmButton = {
                Button(onClick = { showMicRationale = false }) { Text("OK") }
            },
        )
    }

    if (selectedMsgForMenu != null) {
        val target = selectedMsgForMenu!!
        val isMine = target.senderId == myUserId
        AlertDialog(
            onDismissRequest = { selectedMsgForMenu = null },
            containerColor = NavySecondary,
            title = { Text("Message Actions", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("👍", "❤️", "😂", "🙏", "🔥").forEach { emoji ->
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(NavyElevated)
                                    .clickable {
                                        onReactMessage(target.id, emoji)
                                        selectedMsgForMenu = null
                                    }
                                    .padding(8.dp),
                            )
                        }
                    }
                    TextButton(onClick = { replyTarget = target; selectedMsgForMenu = null }) {
                        Text("Reply", color = TextPrimary)
                    }
                    if (isMine && target.messageType == "text" && !target.deletedForAll) {
                        TextButton(onClick = {
                            editingTarget = target
                            composerText = target.body
                            selectedMsgForMenu = null
                        }) {
                            Text("Edit Message", color = AccentBlue)
                        }
                    }
                    TextButton(onClick = { onDeleteMessage(target.id, false); selectedMsgForMenu = null }) {
                        Text("Delete for Me", color = TextSecondary)
                    }
                    if (isMine && !target.deletedForAll) {
                        TextButton(onClick = { onDeleteMessage(target.id, true); selectedMsgForMenu = null }) {
                            Text("Delete for Everyone", color = ErrorCoral)
                        }
                    }
                    if (!isMine && target.senderId.isNotBlank()) {
                        TextButton(onClick = { onReportUser(target.senderId, "harassment"); selectedMsgForMenu = null }) {
                            Text("Report Sender", color = WarningAmber)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMsgForMenu = null }) { Text("Close", color = TextSecondary) }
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
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                if (conversation.type == "group" && conversation.group != null) {
                                    onOpenGroupDetail(conversation.group.resolvedId())
                                }
                            },
                        ) {
                            UserAvatar(avatar, title, size = 38.dp, isOnline = peer?.isOnline == true)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = when {
                                    typingUsers.isNotEmpty() -> "typing..."
                                    conversation.type == "group" -> "${conversation.participants.size} participants"
                                    peer?.isOnline == true -> "Online"
                                    else -> "Offline"
                                }
                                Text(sub, style = MaterialTheme.typography.labelSmall, color = if (typingUsers.isNotEmpty()) AccentBlue else TextSecondary)
                            }
                        }
                    },
                    actions = {
                        if (conversation.type == "private" && peer != null) {
                            IconButton(
                                onClick = { onStartVoiceCall(peer.resolvedId(), peer.displayName) },
                                modifier = Modifier.testTag("chat_voice_call_button"),
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = "Voice call", tint = AccentBlue)
                            }
                            IconButton(
                                onClick = { onStartVideoCall(peer.resolvedId(), peer.displayName) },
                                modifier = Modifier.testTag("chat_video_call_button"),
                            ) {
                                Icon(Icons.Filled.Videocam, contentDescription = "Video call", tint = AccentBlue)
                            }
                        }
                        IconButton(onClick = { showSearchBar = !showSearchBar }) {
                            Icon(Icons.Filled.Search, contentDescription = "Search messages", tint = TextPrimary)
                        }
                        if (conversation.type == "private" && peer != null) {
                            IconButton(onClick = { onBlockUser(peer.resolvedId()) }) {
                                Icon(Icons.Filled.Block, contentDescription = "Block user", tint = ErrorCoral)
                            }
                        }
                    },
                )

                if (showSearchBar) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            onSearchMessages(it)
                        },
                        placeholder = { Text("Search messages...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .background(NavySecondary)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                if (replyTarget != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NavyElevated)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Replying to: ${replyTarget!!.body.take(48)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentBlue,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel reply", tint = TextSecondary)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                if (showAttachmentSheet) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        AssistChip(
                            onClick = {
                                showAttachmentSheet = false
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            label = { Text("Photo / Video") },
                            leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, tint = AccentBlue) },
                        )
                        AssistChip(
                            onClick = {
                                showAttachmentSheet = false
                                docPicker.launch(arrayOf("application/pdf", "text/plain", "*/*"))
                            },
                            label = { Text("Document") },
                            leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, tint = AccentBlue) },
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = { showAttachmentSheet = !showAttachmentSheet }, modifier = Modifier.testTag("attach_button")) {
                        Icon(Icons.Filled.AttachFile, contentDescription = "Attach media or document", tint = AccentBlue)
                    }

                    OutlinedTextField(
                        value = composerText,
                        onValueChange = {
                            composerText = it
                            onTypingChanged(it.isNotBlank())
                        },
                        placeholder = {
                            Text(if (isRecordingVoice) "Recording voice note..." else "Message (E2EE)...")
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                    )

                    if (composerText.isNotBlank()) {
                        IconButton(
                            onClick = {
                                val text = composerText
                                composerText = ""
                                onTypingChanged(false)
                                if (editingTarget != null) {
                                    onEditMessage(editingTarget!!.id, text)
                                    editingTarget = null
                                } else {
                                    onSendText(text, replyTarget?.id)
                                    replyTarget = null
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(PrimaryBlue)
                                .testTag("send_message_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = TextPrimary)
                        }
                    } else {
                        IconButton(
                            onClick = {
                                if (isRecordingVoice) {
                                    val (file, dur) = voiceRecorderPlayer.stopRecording(discard = false)
                                    isRecordingVoice = false
                                    if (file != null) onSendVoice(file, dur)
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        voiceRecorderPlayer.startRecording()
                                        isRecordingVoice = true
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (isRecordingVoice) ErrorCoral else PrimaryBlue)
                                .testTag("voice_record_button"),
                        ) {
                            Icon(
                                imageVector = if (isRecordingVoice) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = if (isRecordingVoice) "Stop & send voice" else "Record voice message",
                                tint = TextPrimary,
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (conversation.type == "private") {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    E2eeInfoBanner()
                }
            }
            if (pendingQueueCount > 0) {
                Text(
                    text = "$pendingQueueCount message(s) queued offline — will sync automatically",
                    style = MaterialTheme.typography.labelMedium,
                    color = WarningAmber,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == myUserId
                    MessageBubble(
                        msg = msg,
                        isMine = isMine,
                        isPlayingThisVoice = playingUrl == msg.mediaUrl && isPlaying,
                        playbackProgress = if (playingUrl == msg.mediaUrl) playbackProgress else 0f,
                        onToggleVoice = { if (msg.mediaUrl.isNotBlank()) voiceRecorderPlayer.togglePlay(msg.mediaUrl) },
                        onLongPress = { selectedMsgForMenu = msg },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    msg: UiMessage,
    isMine: Boolean,
    isPlayingThisVoice: Boolean,
    playbackProgress: Float,
    onToggleVoice: () -> Unit,
    onLongPress: () -> Unit,
) {
    val alignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleBrush = if (isMine) {
        Brush.linearGradient(listOf(OutgoingBubbleTop, OutgoingBubbleBottom))
    } else {
        Brush.linearGradient(listOf(IncomingBubble, IncomingBubble))
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isMine) 18.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 18.dp,
                    )
                )
                .background(bubbleBrush)
                .border(1.dp, if (isMine) PrimaryBlue.copy(alpha = 0.5f) else NavyBorder, RoundedCornerShape(18.dp))
                .combinedClickable(onClick = {}, onLongClick = onLongPress)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (!isMine && msg.senderName.isNotBlank()) {
                Text(msg.senderName, style = MaterialTheme.typography.labelMedium, color = AccentBlue, fontWeight = FontWeight.SemiBold)
            }

            if (msg.messageType == "image" && msg.mediaUrl.isNotBlank()) {
                AsyncImage(
                    model = msg.mediaUrl,
                    contentDescription = "Image message",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.height(6.dp))
            }

            if (msg.messageType == "voice") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp),
                ) {
                    IconButton(
                        onClick = onToggleVoice,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(NavyPrimary.copy(alpha = 0.4f)),
                    ) {
                        Icon(
                            imageVector = if (isPlayingThisVoice) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Play voice message",
                            tint = TextPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        LinearProgressIndicator(
                            progress = { if (isPlayingThisVoice) playbackProgress else 0f },
                            color = AccentBlue,
                            trackColor = NavyPrimary.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${(msg.mediaDurationMs / 1000).coerceAtLeast(1)}s Voice Note",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                        )
                    }
                }
            } else {
                Text(
                    text = if (msg.messageType == "document") "📄 ${msg.fileName.ifBlank { msg.body }}" else msg.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
            }

            if (msg.reactions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                    msg.reactions.forEach { r ->
                        Text(
                            text = r.emoji,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(NavyPrimary.copy(alpha = 0.45f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.align(Alignment.End).padding(top = 4.dp),
            ) {
                if (msg.editedAt != null) {
                    Text("edited • ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Text(formatShortTime(msg.createdAt), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                if (isMine) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = when {
                            msg.isPendingOffline -> Icons.Filled.Schedule
                            msg.isSeen || msg.isDelivered -> Icons.Filled.DoneAll
                            else -> Icons.Filled.Done
                        },
                        contentDescription = "Delivery status",
                        tint = if (msg.isSeen) AccentBlue else TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String? {
    val cursor = context.contentResolver.query(uri, null, null, null, null) ?: return null
    return cursor.use {
        val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (it.moveToFirst() && idx >= 0) it.getString(idx) else null
    }
}
