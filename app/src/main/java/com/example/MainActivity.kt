package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.remote.ConversationDto
import com.example.ui.screens.*
import com.example.ui.theme.ChatLankaTheme
import com.example.ui.viewmodel.ActiveCallPhase
import com.example.ui.viewmodel.CallViewModel
import com.example.ui.viewmodel.MainViewModel

sealed class AppRoute {
    data object Splash : AppRoute()
    data object Auth : AppRoute()
    data object Home : AppRoute()
    data class Chat(val conversation: ConversationDto) : AppRoute()
    data object SearchContacts : AppRoute()
    data object CreateGroup : AppRoute()
    data class GroupDetail(val groupId: String) : AppRoute()
    data object ProfileSettings : AppRoute()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ChatLankaApp

        setContent {
            ChatLankaTheme {
                val mainVm: MainViewModel = viewModel()
                val callVm: CallViewModel = viewModel()

                val session by mainVm.session.collectAsState()
                val socketConnected by mainVm.socketConnected.collectAsState()
                val pendingQueueCount by mainVm.pendingQueueCount.collectAsState()
                val authLoading by mainVm.authLoading.collectAsState()
                val authError by mainVm.authError.collectAsState()
                val recoveryCodeModal by mainVm.recoveryCodeModal.collectAsState()
                val serverTestMessage by mainVm.serverTestMessage.collectAsState()
                val conversations by mainVm.conversations.collectAsState()
                val messages by mainVm.messages.collectAsState()
                val typingUsers by mainVm.typingUsers.collectAsState()
                val groups by mainVm.groups.collectAsState()
                val activeGroupDetail by mainVm.activeGroupDetail.collectAsState()
                val statuses by mainVm.statuses.collectAsState()
                val callHistory by mainVm.callHistory.collectAsState()
                val searchResults by mainVm.searchResults.collectAsState()
                val contacts by mainVm.contacts.collectAsState()
                val blockedUsers by mainVm.blockedUsers.collectAsState()
                val statusMessage by mainVm.statusMessage.collectAsState()

                val callState by callVm.callState.collectAsState()
                val isMuted by callVm.isMuted.collectAsState()
                val isVideoEnabled by callVm.isVideoEnabled.collectAsState()

                var splashDone by remember { mutableStateOf(false) }
                var route by remember { mutableStateOf<AppRoute>(AppRoute.Splash) }
                var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }

                val callPermissionsLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    if (results.values.all { it }) {
                        pendingCallAction?.invoke()
                    }
                    pendingCallAction = null
                }

                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { }

                LaunchedEffect(session.accessToken, splashDone) {
                    if (!splashDone) return@LaunchedEffect
                    if (session.accessToken.isBlank()) {
                        route = AppRoute.Auth
                    } else if (route is AppRoute.Splash || route is AppRoute.Auth) {
                        route = AppRoute.Home
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                fun launchCallWithPermissions(peerId: String, peerName: String, convId: String?, isVideo: Boolean) {
                    val needed = buildList {
                        add(Manifest.permission.RECORD_AUDIO)
                        if (isVideo) add(Manifest.permission.CAMERA)
                    }
                    val allGranted = needed.all {
                        ContextCompat.checkSelfPermission(this@MainActivity, it) == PackageManager.PERMISSION_GRANTED
                    }
                    if (allGranted) {
                        callVm.startOutgoingCall(peerId, peerName, convId, isVideo)
                    } else {
                        pendingCallAction = { callVm.startOutgoingCall(peerId, peerName, convId, isVideo) }
                        callPermissionsLauncher.launch(needed.toTypedArray())
                    }
                }

                if (callState.phase != ActiveCallPhase.IDLE) {
                    CallOverlayScreen(
                        callState = callState,
                        isMuted = isMuted,
                        isVideoEnabled = isVideoEnabled,
                        onAccept = {
                            val needed = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                if (callState.isVideo) add(Manifest.permission.CAMERA)
                            }
                            val allGranted = needed.all {
                                ContextCompat.checkSelfPermission(this@MainActivity, it) == PackageManager.PERMISSION_GRANTED
                            }
                            if (allGranted) {
                                callVm.acceptIncomingCall()
                            } else {
                                pendingCallAction = { callVm.acceptIncomingCall() }
                                callPermissionsLauncher.launch(needed.toTypedArray())
                            }
                        },
                        onReject = callVm::rejectIncomingCall,
                        onEnd = callVm::endActiveCall,
                        onToggleMute = callVm::toggleMute,
                        onToggleCamera = callVm::toggleCamera,
                        onSwitchCamera = callVm::switchCamera,
                        onAttachRenderers = callVm::attachVideoRenderers,
                    )
                    return@ChatLankaTheme
                }

                when (val current = route) {
                    is AppRoute.Splash -> SplashScreen { splashDone = true }

                    is AppRoute.Auth -> AuthScreen(
                        serverUrl = session.serverUrl,
                        serverTestMessage = serverTestMessage,
                        isLoading = authLoading,
                        errorMessage = authError,
                        recoveryCodeModal = recoveryCodeModal,
                        onSaveServerUrl = mainVm::updateServerUrl,
                        onLogin = mainVm::login,
                        onRegister = mainVm::register,
                        onForgotPassword = mainVm::resetPasswordWithRecoveryCode,
                        onDismissRecoveryModal = mainVm::dismissRecoveryCodeModal,
                        onClearError = mainVm::clearBannerMessages,
                    )

                    is AppRoute.Home -> HomeScreen(
                        session = session,
                        socketConnected = socketConnected,
                        conversations = conversations,
                        groups = groups,
                        statuses = statuses,
                        calls = callHistory,
                        onOpenSearch = { route = AppRoute.SearchContacts },
                        onOpenNewChat = { route = AppRoute.SearchContacts },
                        onOpenProfile = {
                            mainVm.loadBlockedUsers()
                            route = AppRoute.ProfileSettings
                        },
                        onOpenConversation = { conv ->
                            mainVm.openConversation(conv)
                            route = AppRoute.Chat(conv)
                        },
                        onOpenGroupDetail = { gid ->
                            mainVm.loadGroupDetail(gid)
                            route = AppRoute.GroupDetail(gid)
                        },
                        onCreateGroupClick = { route = AppRoute.CreateGroup },
                        onTogglePin = mainVm::togglePin,
                        onToggleMute = mainVm::toggleMute,
                        onToggleArchive = mainVm::toggleArchive,
                        onClearChat = mainVm::clearConversation,
                        onLoadConversations = mainVm::loadConversations,
                        onPostTextStatus = mainVm::postTextStatus,
                        onPostImageStatus = { uri, cap -> mainVm.postMediaStatus(uri, cap, false) },
                        onViewStatus = mainVm::markStatusViewed,
                        onDeleteStatus = mainVm::deleteStatus,
                        onStartCall = { uid, name, isVid -> launchCallWithPermissions(uid, name, null, isVid) },
                        onRefreshAll = mainVm::refreshAllHomeData,
                    )

                    is AppRoute.Chat -> {
                        BackHandler { route = AppRoute.Home }
                        ChatScreen(
                            myUserId = session.userId,
                            conversation = current.conversation,
                            messages = messages,
                            typingUsers = typingUsers,
                            pendingQueueCount = pendingQueueCount,
                            voiceRecorderPlayer = app.voiceRecorderPlayer,
                            onBack = { route = AppRoute.Home },
                            onSendText = mainVm::sendTextMessage,
                            onSendMedia = mainVm::sendMediaFromUri,
                            onSendVoice = mainVm::sendVoiceFile,
                            onTypingChanged = mainVm::emitTyping,
                            onSearchMessages = { q -> mainVm.loadMessages(current.conversation.id, 1, q) },
                            onReactMessage = mainVm::reactToMessage,
                            onEditMessage = mainVm::editMessage,
                            onDeleteMessage = mainVm::deleteMessage,
                            onStartVoiceCall = { uid, name -> launchCallWithPermissions(uid, name, current.conversation.id, false) },
                            onStartVideoCall = { uid, name -> launchCallWithPermissions(uid, name, current.conversation.id, true) },
                            onOpenGroupDetail = { gid ->
                                mainVm.loadGroupDetail(gid)
                                route = AppRoute.GroupDetail(gid)
                            },
                            onBlockUser = { uid ->
                                mainVm.blockUser(uid)
                                route = AppRoute.Home
                            },
                            onReportUser = mainVm::reportUser,
                        )
                    }

                    is AppRoute.SearchContacts -> {
                        BackHandler { route = AppRoute.Home }
                        SearchContactsScreen(
                            searchResults = searchResults,
                            contacts = contacts,
                            statusMessage = statusMessage,
                            onBack = { route = AppRoute.Home },
                            onSearch = mainVm::searchUsers,
                            onSyncPhoneContacts = { mainVm.syncDevicePhoneContacts(this@MainActivity) },
                            onStartChatWithUser = { user ->
                                mainVm.startPrivateChat(user) { conv -> route = AppRoute.Chat(conv) }
                            },
                            onBlockUser = mainVm::blockUser,
                            onReportUser = mainVm::reportUser,
                        )
                    }

                    is AppRoute.CreateGroup -> {
                        BackHandler { route = AppRoute.Home }
                        CreateGroupScreen(
                            contacts = contacts,
                            onBack = { route = AppRoute.Home },
                            onCreateGroup = { name, desc, memberIds ->
                                mainVm.createGroup(name, desc, memberIds) { route = AppRoute.Home }
                            },
                        )
                    }

                    is AppRoute.GroupDetail -> {
                        BackHandler { route = AppRoute.Home }
                        GroupDetailScreen(
                            detail = activeGroupDetail,
                            onBack = { route = AppRoute.Home },
                            onLeaveGroup = { gid ->
                                mainVm.leaveGroup(gid) { route = AppRoute.Home }
                            },
                        )
                    }

                    is AppRoute.ProfileSettings -> {
                        BackHandler { route = AppRoute.Home }
                        ProfileSettingsScreen(
                            session = session,
                            e2eeFingerprint = remember { app.e2eeManager.getPublicKeyFingerprint() },
                            blockedUsers = blockedUsers,
                            serverTestMessage = serverTestMessage,
                            statusMessage = statusMessage,
                            onBack = { route = AppRoute.Home },
                            onUpdateProfile = mainVm::updateProfile,
                            onUploadAvatar = mainVm::uploadAvatar,
                            onSaveServerUrl = mainVm::updateServerUrl,
                            onUnblockUser = mainVm::unblockUser,
                            onLogout = mainVm::logout,
                            onDeleteAccount = mainVm::deleteAccount,
                        )
                    }
                }
            }
        }
    }
}
