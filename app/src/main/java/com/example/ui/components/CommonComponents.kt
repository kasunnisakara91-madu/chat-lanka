package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.ui.viewmodel.CountryOption
import com.example.ui.viewmodel.SUPPORTED_COUNTRIES

@Composable
fun ChatLankaLogoMark(size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val grad = Brush.linearGradient(
            colors = listOf(AccentBlue, PrimaryBlue),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        )
        drawRoundRect(
            brush = grad,
            topLeft = Offset(w * 0.1f, h * 0.14f),
            size = Size(w * 0.78f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
        )
        val tail = Path().apply {
            moveTo(w * 0.62f, h * 0.74f)
            lineTo(w * 0.84f, h * 0.88f)
            lineTo(w * 0.78f, h * 0.68f)
            close()
        }
        drawPath(path = tail, brush = grad)

        // Inner crisp wave arc
        drawArc(
            color = Color.White,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.27f, h * 0.29f),
            size = Size(w * 0.44f, h * 0.34f),
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun UserAvatar(
    imageUrl: String,
    displayName: String,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    showOnlineDot: Boolean = true,
) {
    val initials = remember(displayName) {
        displayName.trim().split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "CL" }
    }

    Box(modifier = Modifier.size(size)) {
        if (imageUrl.isNotBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = "$displayName profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(1.5.dp, NavyBorder, CircleShape),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(NavyElevated, PrimaryBlue.copy(alpha = 0.55f))))
                    .border(1.5.dp, AccentBlue.copy(alpha = 0.4f), CircleShape),
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
            }
        }

        if (showOnlineDot && isOnline) {
            Box(
                modifier = Modifier
                    .size(size * 0.26f)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(OnlineGreen)
                    .border(2.dp, NavyPrimary, CircleShape)
            )
        }
    }
}

@Composable
fun CountryDropdownSelector(
    selected: CountryOption,
    onSelect: (CountryOption) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(54.dp)
                .testTag("country_selector_button"),
        ) {
            Text(
                text = "${selected.isoCode} (${selected.callingCode})",
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = NavySecondary,
        ) {
            SUPPORTED_COUNTRIES.forEach { option ->
                DropdownMenuItem(
                    text = { Text("${option.name} (${option.callingCode})", color = TextPrimary) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
fun ServerConfigDialog(
    currentUrl: String,
    statusMessage: String?,
    onDismiss: () -> Unit,
    onSaveAndTest: (String) -> Unit,
) {
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySecondary,
        icon = { Icon(Icons.Filled.Cloud, contentDescription = "Server Settings", tint = AccentBlue) },
        title = { Text("Backend Server URL", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Connect CHAT LANKA to your deployed Node.js + MongoDB backend (e.g. https://your-app.up.railway.app). Use http://10.0.2.2:3000 for local Android emulator testing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("API Base URL") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_url_input"),
                )
                if (!statusMessage.isNullOrBlank()) {
                    Text(statusMessage, style = MaterialTheme.typography.labelMedium, color = AccentBlue)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveAndTest(urlInput) },
                modifier = Modifier.testTag("save_server_url_button"),
            ) {
                Text("Save & Test")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
        },
    )
}

@Composable
fun E2eeInfoBanner() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NavySecondary.copy(alpha = 0.9f))
            .border(1.dp, NavyBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = "End-to-end encrypted",
            tint = OnlineGreen,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "Private chats use ECDH P-256 + AES-256-GCM. Keys stay on your device.",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )
    }
}
