package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import com.example.ui.viewmodel.ActiveCallPhase
import com.example.ui.viewmodel.ActiveCallState
import org.webrtc.SurfaceViewRenderer

@Composable
fun CallOverlayScreen(
    callState: ActiveCallState,
    isMuted: Boolean,
    isVideoEnabled: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onAttachRenderers: (SurfaceViewRenderer?, SurfaceViewRenderer?) -> Unit,
) {
    var localRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var remoteRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    LaunchedEffect(localRenderer, remoteRenderer, callState.phase) {
        if (callState.isVideo && (localRenderer != null || remoteRenderer != null)) {
            onAttachRenderers(localRenderer, remoteRenderer)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyPrimary, NavySecondary, NavyPrimary)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (callState.isVideo && callState.phase == ActiveCallPhase.CONNECTED) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).also { remoteRenderer = it }
                },
                modifier = Modifier.fillMaxSize(),
            )
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).also { localRenderer = it }
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .width(110.dp)
                    .height(150.dp),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!callState.isVideo || callState.phase != ActiveCallPhase.CONNECTED) {
                    Spacer(Modifier.height(48.dp))
                    UserAvatar("", callState.peerName, size = 96.dp, showOnlineDot = false)
                }
                Text(callState.peerName, style = MaterialTheme.typography.headlineMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                val statusLabel = when (callState.phase) {
                    ActiveCallPhase.OUTGOING_RINGING -> "Calling..."
                    ActiveCallPhase.INCOMING_RINGING -> if (callState.isVideo) "Incoming Video Call" else "Incoming Voice Call"
                    ActiveCallPhase.CONNECTED -> String.format("%02d:%02d", callState.elapsedSeconds / 60, callState.elapsedSeconds % 60)
                    ActiveCallPhase.IDLE -> ""
                }
                Text(statusLabel, style = MaterialTheme.typography.titleMedium, color = AccentBlue)
            }

            if (callState.phase == ActiveCallPhase.INCOMING_RINGING) {
                Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                    IconButton(
                        onClick = onReject,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(ErrorCoral)
                            .testTag("call_reject_button"),
                    ) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "Reject call", tint = TextPrimary)
                    }
                    IconButton(
                        onClick = onAccept,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen)
                            .testTag("call_accept_button"),
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = "Accept call", tint = NavyPrimary)
                    }
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (isMuted) AccentBlue else NavyElevated)
                            .testTag("call_mute_button"),
                    ) {
                        Icon(
                            if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = "Toggle mute",
                            tint = TextPrimary,
                        )
                    }
                    if (callState.isVideo) {
                        IconButton(
                            onClick = onToggleCamera,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(if (!isVideoEnabled) AccentBlue else NavyElevated),
                        ) {
                            Icon(
                                if (isVideoEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                contentDescription = "Toggle camera",
                                tint = TextPrimary,
                            )
                        }
                        IconButton(
                            onClick = onSwitchCamera,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(NavyElevated),
                        ) {
                            Icon(Icons.Filled.Cameraswitch, contentDescription = "Switch camera", tint = TextPrimary)
                        }
                    }
                    IconButton(
                        onClick = onEnd,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(ErrorCoral)
                            .testTag("call_end_button"),
                    ) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = TextPrimary)
                    }
                }
            }
        }
    }
}
