package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.firebase.launchGoogleSignIn
import com.example.data.firebase.registerWithEmailVerification
import com.example.data.firebase.sendPasswordResetEmailLink
import com.example.data.firebase.signInWithEmailPassword
import com.example.ui.components.CaptchaRowBox
import com.example.ui.components.generateCaptchaCode
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenBg
import com.example.ui.theme.UrgentRed
import com.example.ui.theme.UrgentRedBg
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PortalEmeraldDark = Color(0xFF043B2E)
private val PortalEmeraldMid = Color(0xFF065F46)
private val PortalTealStrip = Color(0xFF00897B)
private val PortalTealText = Color(0xFF0B6B5F)
private val PortalNotesBg = Color(0xFFF0FAFA)
private val PortalNotesBorder = Color(0xFFD2EBEB)
private val PortalCanvasBg = Color(0xFFF3F6F6)
private val PortalBorder = Color(0xFFD7E2E0)
private val PortalLinkBlue = Color(0xFF1E3A8A)
private val RequiredRed = Color(0xFFDC2626)

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var loginId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var captchaCode by remember { mutableStateOf(generateCaptchaCode()) }
    var captchaInput by remember { mutableStateOf("") }
    var failedAttempts by remember { mutableIntStateOf(0) }

    var isEmailLoading by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showGenerateDialog by remember { mutableStateOf(false) }

    // Live portal clock strip
    var liveClock by remember { mutableStateOf(formatPortalClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            liveClock = formatPortalClock()
            delay(1000L)
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PortalCanvasBg)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .testTag("login_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Emerald-Teal Portal Header (original India Tender Hub branding)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(PortalEmeraldDark, PortalEmeraldMid, Color(0xFF0B7A67))
                    )
                )
                .padding(top = statusBarTop + 14.dp, bottom = 14.dp, start = 16.dp, end = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CrispWhite.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.25f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_tender_hub_emblem),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = CrispWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Public Procurement Tender Hub • GeM / CPPP / State",
                        style = MaterialTheme.typography.labelSmall,
                        color = CrispWhite.copy(alpha = 0.86f)
                    )
                }
            }
        }

        // Teal Date/Time Strip
        Surface(
            color = CrispWhite,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(PortalTealStrip)
                        .height(36.dp)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = liveClock,
                        color = CrispWhite,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Rounded.Campaign,
                    contentDescription = null,
                    tint = PortalTealStrip,
                    modifier = Modifier
                        .padding(end = 16.dp)
                        .size(20.dp)
                )
            }
        }

        // Main Centered Body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            // Section Heading
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = PortalTealStrip,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "User login",
                    style = MaterialTheme.typography.titleLarge,
                    color = PortalTealText,
                    fontWeight = FontWeight.Bold
                )
            }

            // Crisp White Portal Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CrispWhite,
                border = BorderStroke(1.dp, PortalBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp)) {
                    // Notes Callout Box
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PortalNotesBg,
                        border = BorderStroke(1.dp, PortalNotesBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = PortalEmeraldMid,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Notes",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            NoteBullet("Enter your Login ID (Email), Password & Captcha, or tap Continue with Google for instant access.")
                            Spacer(modifier = Modifier.height(4.dp))
                            NoteBullet("Use Generate / Forgot password to receive a verification or password reset link on your email.")
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Login ID Field
                    RequiredLabel("Login ID (Email)")
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = loginId,
                        onValueChange = {
                            loginId = it
                            errorMessage = null
                        },
                        placeholder = { Text("Enter email Login ID") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(8.dp),
                        colors = portalFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_id_input")
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Password Field
                    RequiredLabel("Password")
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        placeholder = { Text("Enter password") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier.testTag("toggle_password_visibility")
                            ) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = Color(0xFF64748B)
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(8.dp),
                        colors = portalFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_password_input")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Generate / Forgot password link
                    Text(
                        text = "Generate / Forgot password",
                        color = PortalLinkBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                errorMessage = null
                                infoMessage = null
                                showGenerateDialog = true
                            }
                            .padding(vertical = 8.dp, horizontal = 2.dp)
                            .testTag("generate_forgot_password_link")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Captcha Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CaptchaRowBox(
                            captchaCode = captchaCode,
                            onRefresh = {
                                captchaCode = generateCaptchaCode()
                                captchaInput = ""
                            }
                        )
                        OutlinedTextField(
                            value = captchaInput,
                            onValueChange = {
                                captchaInput = it
                                errorMessage = null
                            },
                            placeholder = { Text("Enter captcha", fontSize = 13.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            shape = RoundedCornerShape(8.dp),
                            colors = portalFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("captcha_input")
                        )
                    }

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = UrgentRedBg,
                            border = BorderStroke(1.dp, UrgentRed.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = UrgentRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (infoMessage != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = LiveGreenBg,
                            border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = infoMessage ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = LiveGreen,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Clear & Proceed Buttons (exact portal style)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                    ) {
                        OutlinedButton(
                            onClick = {
                                loginId = ""
                                password = ""
                                captchaInput = ""
                                errorMessage = null
                                infoMessage = null
                                captchaCode = generateCaptchaCode()
                            },
                            enabled = !isEmailLoading && !isGoogleLoading,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, PortalBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("login_clear_button")
                        ) {
                            Text(
                                text = "Clear",
                                color = Color(0xFF334155),
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                when {
                                    loginId.trim().isEmpty() || !loginId.contains("@") ->
                                        errorMessage = "Please enter a valid email Login ID."
                                    password.isEmpty() ->
                                        errorMessage = "Please enter your password."
                                    !captchaInput.trim().equals(captchaCode, ignoreCase = false) -> {
                                        errorMessage = "Captcha does not match. Please try again."
                                        captchaCode = generateCaptchaCode()
                                        captchaInput = ""
                                    }
                                    else -> {
                                        isEmailLoading = true
                                        signInWithEmailPassword(
                                            email = loginId,
                                            password = password,
                                            scope = scope,
                                            onSuccess = {
                                                isEmailLoading = false
                                                failedAttempts = 0
                                                onLoginSuccess()
                                            },
                                            onError = { msg ->
                                                isEmailLoading = false
                                                failedAttempts += 1
                                                captchaCode = generateCaptchaCode()
                                                captchaInput = ""
                                                errorMessage = msg
                                                if (failedAttempts >= 5) {
                                                    showGenerateDialog = true
                                                }
                                            }
                                        )
                                    }
                                }
                            },
                            enabled = !isEmailLoading && !isGoogleLoading,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(PortalEmeraldDark, PortalTealStrip)
                                    )
                                )
                                .testTag("login_proceed_button")
                        ) {
                            if (isEmailLoading) {
                                CircularProgressIndicator(
                                    color = CrispWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Text(
                                    text = "Proceed",
                                    color = CrispWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // OR Divider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = PortalBorder)
                        Text(
                            text = "  OR  ",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF64748B)
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = PortalBorder)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Google Sign-In Button (real Credential Manager flow)
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            infoMessage = null
                            isGoogleLoading = true
                            launchGoogleSignIn(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = {
                                    isGoogleLoading = false
                                    onLoginSuccess()
                                },
                                onAuthError = { msg ->
                                    isGoogleLoading = false
                                    errorMessage = msg
                                },
                                onAuthCancelled = {
                                    isGoogleLoading = false
                                }
                            )
                        },
                        enabled = !isGoogleLoading && !isEmailLoading,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, PortalEmeraldMid),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFFF6FBF9),
                            contentColor = PortalEmeraldDark
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("login_google_button")
                    ) {
                        if (isGoogleLoading) {
                            CircularProgressIndicator(
                                color = PortalEmeraldMid,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Signing in with Google…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = PortalEmeraldMid,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.continue_with_google),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Subtle guest option so users are never locked out of public tenders
                    androidx.compose.material3.TextButton(
                        onClick = onContinueAsGuest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("continue_as_guest_button")
                    ) {
                        Text(
                            text = "Skip for now & browse tenders",
                            color = PortalTealText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Independent tender aggregator app — not affiliated with any government department.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showGenerateDialog) {
        GenerateOrResetPasswordDialog(
            initialEmail = loginId,
            onDismiss = { showGenerateDialog = false },
            onMessage = { msg ->
                infoMessage = msg
                errorMessage = null
                showGenerateDialog = false
            }
        )
    }
}

@Composable
private fun GenerateOrResetPasswordDialog(
    initialEmail: String,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var tabIndex by remember { mutableIntStateOf(0) }
    var email by remember { mutableStateOf(initialEmail) }
    var newPassword by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = CrispWhite,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Generate / Reset ID",
                        style = MaterialTheme.typography.titleMedium,
                        color = PortalEmeraldDark,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                TabRow(selectedTabIndex = tabIndex, containerColor = CrispWhite) {
                    Tab(
                        selected = tabIndex == 0,
                        onClick = { tabIndex = 0; dialogError = null },
                        text = { Text("Create ID") }
                    )
                    Tab(
                        selected = tabIndex == 1,
                        onClick = { tabIndex = 1; dialogError = null },
                        text = { Text("Reset Link") }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (tabIndex == 0) {
                        "Create your Login ID & Password. Firebase will email a verification link to confirm your mail (custom 6-digit OTP requires a backend mail server)."
                    } else {
                        "Enter your registered email to receive a real Firebase password reset / setup link in your inbox."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF475569)
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; dialogError = null },
                    label = { Text("Email Address") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_email_input")
                )

                if (tabIndex == 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it; dialogError = null },
                        label = { Text("Set Password (min 6 chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_password_input")
                    )
                }

                if (dialogError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = dialogError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = UrgentRed
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        dialogError = null
                        if (!email.contains("@")) {
                            dialogError = "Enter a valid email address."
                            return@Button
                        }
                        if (tabIndex == 0) {
                            if (newPassword.length < 6) {
                                dialogError = "Password must be at least 6 characters."
                                return@Button
                            }
                            isBusy = true
                            registerWithEmailVerification(
                                email = email,
                                password = newPassword,
                                scope = scope,
                                onSuccess = { msg ->
                                    isBusy = false
                                    onMessage(msg)
                                },
                                onError = { msg ->
                                    isBusy = false
                                    dialogError = msg
                                }
                            )
                        } else {
                            isBusy = true
                            sendPasswordResetEmailLink(
                                email = email,
                                scope = scope,
                                onSuccess = { msg ->
                                    isBusy = false
                                    onMessage(msg)
                                },
                                onError = { msg ->
                                    isBusy = false
                                    dialogError = msg
                                }
                            )
                        }
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PortalEmeraldMid),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("dialog_send_email_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = CrispWhite,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = if (tabIndex == 0) "Create ID & Send Verify Mail" else "Send Reset Mail Link",
                            color = CrispWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequiredLabel(text: String) {
    Text(
        text = buildAnnotatedString {
            append(text)
            append(" ")
            withStyle(SpanStyle(color = RequiredRed, fontWeight = FontWeight.Bold)) {
                append("*")
            }
        },
        style = MaterialTheme.typography.bodyMedium,
        color = Color(0xFF1F2937),
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun NoteBullet(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = "•  ",
            color = Color(0xFF1F2937),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        Text(
            text = text,
            color = Color(0xFF334155),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun portalFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = PortalTealStrip,
    unfocusedBorderColor = PortalBorder,
    focusedContainerColor = CrispWhite,
    unfocusedContainerColor = CrispWhite,
    cursorColor = PortalTealStrip
)

private fun formatPortalClock(): String {
    val fmt = SimpleDateFormat("EEE dd-MMM-yyyy HH:mm:ss", Locale.US)
    return fmt.format(Date()).replaceFirstChar { it.uppercase() }
        .let { s -> s.take(3).uppercase() + s.drop(3) }
}
