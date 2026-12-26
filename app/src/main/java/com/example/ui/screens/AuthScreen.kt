package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.data.attemptAutoSignIn
import com.example.data.onGoogleSignInClicked
import com.example.data.startPhoneOtpVerification
import com.example.data.verifyPhoneOtpCode
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.CyanPrismContainer
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.StudioSurface
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    isFirebaseConfigured: Boolean = true,
    onOpenLocalStudio: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isSignUpMode by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var resendCountdown by remember { mutableIntStateOf(0) }

    var isOtpBusy by remember { mutableStateOf(false) }
    var isGoogleBusy by remember { mutableStateOf(false) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember(isFirebaseConfigured) {
        mutableStateOf<String?>(
            if (isFirebaseConfigured) null
            else "Cloud login (OTP & Google) requires GOOGLE_SERVICES_JSON in GitHub Actions secrets. You can still use the full On-Device Studio below right now."
        )
    }

    LaunchedEffect(isFirebaseConfigured) {
        if (!isFirebaseConfigured) return@LaunchedEffect
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope,
        )
    }

    LaunchedEffect(resendCountdown) {
        if (resendCountdown > 0) {
            delay(1000L)
            resendCountdown -= 1
        }
    }

    val previewHero = if (LocalInspectionMode.current) painterResource(R.drawable.img_studio_hero) else null
    val previewLogo = if (LocalInspectionMode.current) painterResource(R.drawable.ic_cineforge_mark) else null
    val isAnyBusy = isOtpBusy || isGoogleBusy
    val inOtpStep = verificationId != null

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyanPrism,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
        focusedLabelColor = CyanPrism,
        unfocusedLabelColor = InkSecondary,
        cursorColor = CyanPrism,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedLeadingIconColor = CyanPrism,
        unfocusedLeadingIconColor = InkSecondary,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
    ) {
        AsyncImage(
            model = R.drawable.img_studio_hero,
            contentDescription = stringResource(R.string.cd_hero_banner),
            placeholder = previewHero,
            error = previewHero,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .align(Alignment.TopCenter),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to ObsidianVoid.copy(alpha = 0.30f),
                        0.28f to ObsidianVoid.copy(alpha = 0.72f),
                        0.50f to ObsidianVoid.copy(alpha = 0.96f),
                        1.0f to ObsidianVoid,
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top Brand Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 6.dp),
            ) {
                AsyncImage(
                    model = R.drawable.ic_cineforge_mark,
                    contentDescription = stringResource(R.string.cd_app_logo),
                    placeholder = previewLogo,
                    error = previewLogo,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, CyanPrism.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "AUTONOMOUS 3D STUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPrism,
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                color = CyanPrism.copy(alpha = 0.12f),
                shape = CircleShape,
                modifier = Modifier.border(1.dp, CyanPrism.copy(alpha = 0.35f), CircleShape),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = CyanPrism,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "MULTI-MODEL AI PIPELINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPrism,
                    )
                }
            }

            Text(
                text = stringResource(R.string.auth_headline),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FeatureBadge(Icons.Rounded.MovieFilter, "3D Motion", CyanPrism)
                FeatureBadge(Icons.Rounded.RecordVoiceOver, "AI Voice", CinemaAmber)
                FeatureBadge(Icons.Rounded.GraphicEq, "Beat Sync", PulseCoral)
                FeatureBadge(Icons.Rounded.HighQuality, "4K MP4", CyanPrism)
            }

            // Sign In / Sign Up OTP Card
            Surface(
                color = StudioSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !isSignUpMode,
                            onClick = {
                                isSignUpMode = false
                                errorMessage = if (isFirebaseConfigured) null else errorMessage
                            },
                            enabled = !inOtpStep && !isAnyBusy,
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = CyanPrismContainer,
                                activeContentColor = CyanPrism,
                                inactiveContainerColor = ObsidianVoid.copy(alpha = 0.6f),
                                inactiveContentColor = InkSecondary,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("auth_mode_login"),
                        ) {
                            Text(stringResource(R.string.auth_tab_login))
                        }
                        SegmentedButton(
                            selected = isSignUpMode,
                            onClick = {
                                isSignUpMode = true
                                errorMessage = if (isFirebaseConfigured) null else errorMessage
                            },
                            enabled = !inOtpStep && !isAnyBusy,
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = CyanPrismContainer,
                                activeContentColor = CyanPrism,
                                inactiveContainerColor = ObsidianVoid.copy(alpha = 0.6f),
                                inactiveContentColor = InkSecondary,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("auth_mode_signup"),
                        ) {
                            Text(stringResource(R.string.auth_tab_signup))
                        }
                    }

                    if (!inOtpStep) {
                        if (isSignUpMode) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text(stringResource(R.string.auth_name_label)) },
                                leadingIcon = {
                                    Icon(imageVector = Icons.Rounded.Person, contentDescription = null)
                                },
                                singleLine = true,
                                enabled = !isAnyBusy && isFirebaseConfigured,
                                colors = textFieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_name_input"),
                            )
                        }

                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { input ->
                                phoneInput = input.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }
                            },
                            label = { Text(stringResource(R.string.auth_phone_label)) },
                            placeholder = { Text(stringResource(R.string.auth_phone_hint)) },
                            supportingText = { Text(stringResource(R.string.auth_phone_helper)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Phone, contentDescription = null)
                            },
                            singleLine = true,
                            enabled = !isAnyBusy && isFirebaseConfigured,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            colors = textFieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_phone_input"),
                        )

                        Button(
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                isOtpBusy = true
                                startPhoneOtpVerification(
                                    context = context,
                                    rawPhoneNumber = phoneInput,
                                    displayName = if (isSignUpMode) fullName else null,
                                    scope = scope,
                                    onCodeSent = { verId, token ->
                                        isOtpBusy = false
                                        verificationId = verId
                                        resendToken = token
                                        resendCountdown = 60
                                        infoMessage = "OTP sent to ${phoneInput.trim()}."
                                    },
                                    onAutoVerified = {
                                        isOtpBusy = false
                                        onAuthSuccess()
                                    },
                                    onError = { msg ->
                                        isOtpBusy = false
                                        errorMessage = msg
                                    },
                                )
                            },
                            enabled = !isAnyBusy && isFirebaseConfigured && phoneInput.count { it.isDigit() } >= 8,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrism,
                                contentColor = ObsidianVoid,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("send_otp_button"),
                        ) {
                            if (isOtpBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = ObsidianVoid,
                                    strokeWidth = 2.5.dp,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.auth_send_otp),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { input ->
                                otpCode = input.filter { it.isDigit() }.take(6)
                            },
                            label = { Text(stringResource(R.string.auth_otp_label)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Sms, contentDescription = null)
                            },
                            singleLine = true,
                            enabled = !isAnyBusy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = textFieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("otp_code_input"),
                        )

                        Button(
                            onClick = {
                                val verId = verificationId ?: return@Button
                                errorMessage = null
                                isOtpBusy = true
                                verifyPhoneOtpCode(
                                    context = context,
                                    verificationId = verId,
                                    otpCode = otpCode,
                                    displayName = if (isSignUpMode) fullName else null,
                                    scope = scope,
                                    onSuccess = {
                                        isOtpBusy = false
                                        onAuthSuccess()
                                    },
                                    onError = { msg ->
                                        isOtpBusy = false
                                        errorMessage = msg
                                    },
                                )
                            },
                            enabled = !isAnyBusy && otpCode.length == 6,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrism,
                                contentColor = ObsidianVoid,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("verify_otp_button"),
                        ) {
                            if (isOtpBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = ObsidianVoid,
                                    strokeWidth = 2.5.dp,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.auth_verify_otp),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    verificationId = null
                                    otpCode = ""
                                    infoMessage = null
                                    errorMessage = null
                                    resendCountdown = 0
                                },
                                enabled = !isAnyBusy,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("change_phone_button"),
                            ) {
                                Text(stringResource(R.string.auth_change_number), color = InkSecondary)
                            }
                            TextButton(
                                onClick = {
                                    errorMessage = null
                                    infoMessage = null
                                    isOtpBusy = true
                                    startPhoneOtpVerification(
                                        context = context,
                                        rawPhoneNumber = phoneInput,
                                        displayName = if (isSignUpMode) fullName else null,
                                        scope = scope,
                                        resendToken = resendToken,
                                        onCodeSent = { verId, token ->
                                            isOtpBusy = false
                                            verificationId = verId
                                            resendToken = token
                                            resendCountdown = 60
                                            infoMessage = "New OTP sent to ${phoneInput.trim()}."
                                        },
                                        onAutoVerified = {
                                            isOtpBusy = false
                                            onAuthSuccess()
                                        },
                                        onError = { msg ->
                                            isOtpBusy = false
                                            errorMessage = msg
                                        },
                                    )
                                },
                                enabled = !isAnyBusy && resendCountdown == 0,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("resend_otp_button"),
                            ) {
                                Text(
                                    text = if (resendCountdown > 0) "Resend (${resendCountdown}s)"
                                    else stringResource(R.string.auth_resend_otp),
                                    color = if (resendCountdown > 0) InkSecondary else CyanPrism,
                                )
                            }
                        }
                    }

                    if (infoMessage != null) {
                        Surface(
                            color = CyanPrismContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = infoMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanPrism,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    if (!isFirebaseConfigured && onOpenLocalStudio != null) {
                        Button(
                            onClick = onOpenLocalStudio,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrism,
                                contentColor = ObsidianVoid,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("open_local_studio_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.auth_open_local_studio),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        )
                        Text(
                            text = stringResource(R.string.auth_or_divider),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            infoMessage = null
                            isGoogleBusy = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isGoogleBusy = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isGoogleBusy = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = { isGoogleBusy = false },
                            )
                        },
                        enabled = !isAnyBusy && isFirebaseConfigured,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("google_sign_in_button"),
                    ) {
                        if (isGoogleBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = CyanPrism,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.sign_in_google),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isFirebaseConfigured) MaterialTheme.colorScheme.onSurface else InkSecondary,
                            )
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.auth_privacy_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }

        // Keep system status bar icons crisp when scrolling
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(ObsidianVoid.copy(alpha = 0.88f))
                .align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun FeatureBadge(icon: ImageVector, label: String, tint: Color) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
