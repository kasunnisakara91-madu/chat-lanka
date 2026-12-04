package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.ChatLankaLogoMark
import com.example.ui.components.CountryDropdownSelector
import com.example.ui.components.ServerConfigDialog
import com.example.ui.theme.*
import com.example.ui.viewmodel.SUPPORTED_COUNTRIES

enum class AuthMode { LOGIN, REGISTER, FORGOT_PASSWORD }

@Composable
fun AuthScreen(
    serverUrl: String,
    serverTestMessage: String?,
    isLoading: Boolean,
    errorMessage: String?,
    recoveryCodeModal: String?,
    onSaveServerUrl: (String) -> Unit,
    onLogin: (String, String, String) -> Unit,
    onRegister: (String, String, String, String, String, String, Uri?) -> Unit,
    onForgotPassword: (String, String, String, String) -> Unit,
    onDismissRecoveryModal: () -> Unit,
    onClearError: () -> Unit,
) {
    var mode by remember { mutableStateOf(AuthMode.LOGIN) }
    var selectedCountry by remember { mutableStateOf(SUPPORTED_COUNTRIES.first()) }
    var phone by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var recoveryCodeInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    var showServerDialog by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        avatarUri = uri
    }

    if (showServerDialog) {
        ServerConfigDialog(
            currentUrl = serverUrl,
            statusMessage = serverTestMessage,
            onDismiss = { showServerDialog = false },
            onSaveAndTest = onSaveServerUrl,
        )
    }

    if (!recoveryCodeModal.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onDismissRecoveryModal,
            containerColor = NavySecondary,
            icon = { Icon(Icons.Filled.VerifiedUser, contentDescription = "Recovery Code", tint = OnlineGreen) },
            title = { Text("Save Your Recovery Code", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(id = R.string.otp_limitation_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Surface(
                        color = NavyPrimary,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = recoveryCodeModal,
                            style = MaterialTheme.typography.titleLarge,
                            color = AccentBlue,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = onDismissRecoveryModal) { Text("I Saved It") }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyPrimary, NavySecondary, NavyPrimary)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChatLankaLogoMark(size = 38.dp)
                    Column {
                        Text("CHAT LANKA", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text("CONNECT • CHAT • SHARE", style = MaterialTheme.typography.labelSmall, color = AccentBlue)
                    }
                }
                IconButton(
                    onClick = { showServerDialog = true },
                    modifier = Modifier.testTag("server_settings_button"),
                ) {
                    Icon(Icons.Filled.SettingsEthernet, contentDescription = "Configure Backend Server", tint = AccentBlue)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Mode switcher pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(NavySecondary)
                    .padding(4.dp),
            ) {
                listOf(AuthMode.LOGIN to "Sign In", AuthMode.REGISTER to "Create Account").forEach { (target, label) ->
                    val active = mode == target
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) PrimaryBlue else NavySecondary)
                            .clickable {
                                mode = target
                                onClearError()
                            }
                            .testTag("auth_tab_${target.name.lowercase()}"),
                    ) {
                        Text(
                            text = label,
                            color = if (active) TextPrimary else TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = NavySecondary),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, NavyBorder, RoundedCornerShape(22.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (mode == AuthMode.REGISTER) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(NavyElevated)
                                    .border(1.5.dp, AccentBlue, CircleShape)
                                    .clickable {
                                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                    .testTag("register_avatar_picker"),
                            ) {
                                if (avatarUri != null) {
                                    AsyncImage(
                                        model = avatarUri,
                                        contentDescription = "Selected avatar",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Filled.AddAPhoto, contentDescription = "Pick profile photo", tint = AccentBlue)
                                }
                            }
                            Column {
                                Text("Profile Picture (Optional)", color = TextPrimary, fontWeight = FontWeight.Medium)
                                Text("Tap to choose from gallery", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        CountryDropdownSelector(
                            selected = selectedCountry,
                            onSelect = { selectedCountry = it },
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone Number") },
                            placeholder = { Text("077 123 4567") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phone_input"),
                        )
                    }

                    if (mode == AuthMode.REGISTER) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            placeholder = { Text("kasun_lk") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("username_input"),
                        )
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Display Name") },
                            placeholder = { Text("Kasun Perera") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("display_name_input"),
                        )
                    }

                    if (mode == AuthMode.FORGOT_PASSWORD) {
                        OutlinedTextField(
                            value = recoveryCodeInput,
                            onValueChange = { recoveryCodeInput = it },
                            label = { Text("Verified Recovery Code") },
                            placeholder = { Text("XXXX-XXXX-XXXX-XXXX") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recovery_code_input"),
                        )
                    }

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (mode == AuthMode.FORGOT_PASSWORD) "New Password" else "Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle password visibility",
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_input"),
                    )

                    if (mode == AuthMode.REGISTER) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text("Confirm Password") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_password_input"),
                        )
                        Text(
                            text = stringResource(id = R.string.otp_limitation_note),
                            style = MaterialTheme.typography.labelMedium,
                            color = WarningAmber,
                        )
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = ErrorCoral.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = errorMessage,
                                color = ErrorCoral,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Button(
                        enabled = !isLoading,
                        onClick = {
                            when (mode) {
                                AuthMode.LOGIN -> onLogin(selectedCountry.isoCode, phone, password)
                                AuthMode.REGISTER -> onRegister(
                                    selectedCountry.isoCode,
                                    phone,
                                    username,
                                    displayName,
                                    password,
                                    confirmPassword,
                                    avatarUri,
                                )
                                AuthMode.FORGOT_PASSWORD -> onForgotPassword(
                                    selectedCountry.isoCode,
                                    phone,
                                    recoveryCodeInput,
                                    password,
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("auth_submit_button"),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = TextPrimary, strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = when (mode) {
                                    AuthMode.LOGIN -> "Sign In to CHAT LANKA"
                                    AuthMode.REGISTER -> "Create CHAT LANKA Account"
                                    AuthMode.FORGOT_PASSWORD -> "Verify Recovery Code & Reset"
                                },
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            onClick = {
                                mode = if (mode == AuthMode.FORGOT_PASSWORD) AuthMode.LOGIN else AuthMode.FORGOT_PASSWORD
                                onClearError()
                            },
                            modifier = Modifier.testTag("forgot_password_toggle"),
                        ) {
                            Text(
                                if (mode == AuthMode.FORGOT_PASSWORD) "Back to Sign In" else "Forgot Password?",
                                color = AccentBlue,
                            )
                        }
                        TextButton(onClick = { showServerDialog = true }) {
                            Text("Server: ${serverUrl.removePrefix("https://").removePrefix("http://").take(18)}", color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
