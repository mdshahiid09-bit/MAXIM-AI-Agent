package com.maxim.jarvis.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.AiOrbState
import com.maxim.jarvis.core.designsystem.component.AnimatedAiOrb
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.security.AppLockManager
import com.maxim.jarvis.core.security.AppLockMethod
import com.maxim.jarvis.core.security.BiometricHelper

/**
 * Full-screen PIN, Password, and Biometric unlock overlay backed by [AppLockManager]
 * and [BiometricHelper].
 */
@Composable
fun AppLockGateScreen(
    appLockManager: AppLockManager,
    biometricHelper: BiometricHelper,
    modifier: Modifier = Modifier,
    onUnlocked: () -> Unit = {},
) {
    val lockState by appLockManager.lockState.collectAsStateWithLifecycle()
    val failedAttempts by appLockManager.failedAttempts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val extendedColors = MaximTheme.extendedColors

    var pinInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var biometricPromptedOnce by rememberSaveable { mutableStateOf(false) }

    val canUseBiometrics = remember(lockState.isBiometricEnabled) {
        appLockManager.canUnlockWithBiometrics()
    }

    val launchBiometricPrompt = remember(activity, appLockManager, biometricHelper) {
        {
            if (activity == null) {
                errorMessage = "Biometric prompt requires a FragmentActivity host. Use PIN or password."
            } else {
                errorMessage = null
                biometricHelper.authenticate(
                    activity = activity,
                    title = "Unlock MAXIM",
                    subtitle = "Verify your identity to access your assistant",
                    allowDeviceCredential = lockState.activeMethod == AppLockMethod.BIOMETRIC_ONLY,
                    onSuccess = {
                        appLockManager.markUnlocked()
                        pinInput = ""
                        passwordInput = ""
                        errorMessage = null
                        onUnlocked()
                    },
                    onError = { message ->
                        errorMessage = message
                    },
                )
            }
        }
    }

    LaunchedEffect(lockState.isLocked, canUseBiometrics) {
        if (lockState.isLocked && canUseBiometrics && !biometricPromptedOnce) {
            biometricPromptedOnce = true
            launchBiometricPrompt()
        }
        if (!lockState.isLocked) {
            biometricPromptedOnce = false
            pinInput = ""
            passwordInput = ""
            errorMessage = null
        }
    }

    AnimatedVisibility(
        visible = lockState.isEnabled && lockState.isLocked,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = if (extendedColors.isDark) {
                        MaximGradients.BackgroundDark
                    } else {
                        MaximGradients.BackgroundLight
                    },
                )
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedAiOrb(
                    state = if (errorMessage != null) AiOrbState.Thinking else AiOrbState.Idle,
                    size = 96.dp,
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = MaximIcons.Lock,
                        contentDescription = null,
                        tint = extendedColors.cyan,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "MAXIM Locked",
                        style = MaximTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = extendedColors.textPrimary,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = when (lockState.activeMethod) {
                        AppLockMethod.PIN -> "Enter your PIN to continue"
                        AppLockMethod.PASSWORD -> "Enter your password to continue"
                        AppLockMethod.BIOMETRIC_ONLY -> "Verify with biometrics to continue"
                        AppLockMethod.NONE -> ""
                    },
                    style = MaximTheme.typography.bodyMedium,
                    color = extendedColors.textSecondary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(20.dp))

                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaximShapeTokens.Card,
                    glowColor = if (errorMessage != null) extendedColors.errorGlow else extendedColors.cyanGlow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when (lockState.activeMethod) {
                            AppLockMethod.PIN -> {
                                PinDotsIndicator(
                                    filledCount = pinInput.length,
                                    maxCount = AppLockManager.MIN_PIN_LENGTH.coerceAtLeast(pinInput.length),
                                    hasError = errorMessage != null,
                                )

                                Spacer(modifier = Modifier.height(18.dp))

                                PinKeypad(
                                    onDigitClick = { digit ->
                                        if (pinInput.length < AppLockManager.MAX_PIN_LENGTH) {
                                            errorMessage = null
                                            pinInput += digit
                                        }
                                    },
                                    onBackspaceClick = {
                                        if (pinInput.isNotEmpty()) {
                                            errorMessage = null
                                            pinInput = pinInput.dropLast(1)
                                        }
                                    },
                                    onSubmitClick = {
                                        if (pinInput.length < AppLockManager.MIN_PIN_LENGTH) {
                                            errorMessage = "Enter at least ${AppLockManager.MIN_PIN_LENGTH} digits"
                                        } else if (appLockManager.validatePin(pinInput)) {
                                            pinInput = ""
                                            errorMessage = null
                                            onUnlocked()
                                        } else {
                                            pinInput = ""
                                            errorMessage = "Incorrect PIN"
                                        }
                                    },
                                    submitEnabled = pinInput.length >= AppLockManager.MIN_PIN_LENGTH,
                                )
                            }

                            AppLockMethod.PASSWORD -> {
                                val submitPassword = {
                                    if (passwordInput.isEmpty()) {
                                        errorMessage = "Enter your password"
                                    } else if (appLockManager.validatePassword(passwordInput)) {
                                        passwordInput = ""
                                        errorMessage = null
                                        onUnlocked()
                                    } else {
                                        errorMessage = "Incorrect password"
                                    }
                                }

                                MaximTextField(
                                    value = passwordInput,
                                    onValueChange = {
                                        passwordInput = it
                                        errorMessage = null
                                    },
                                    label = "App Password",
                                    placeholder = "Enter password",
                                    leadingIcon = MaximIcons.Lock,
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) {
                                                    MaximIcons.VisibilityOff
                                                } else {
                                                    MaximIcons.Visibility
                                                },
                                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                                tint = extendedColors.textSecondary,
                                            )
                                        }
                                    },
                                    visualTransformation = if (passwordVisible) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    keyboardType = KeyboardType.Password,
                                    capitalization = KeyboardCapitalization.None,
                                    imeAction = ImeAction.Done,
                                    keyboardActions = KeyboardActions(onDone = { submitPassword() }),
                                    errorText = errorMessage,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                MaximPrimaryButton(
                                    text = "Unlock",
                                    onClick = submitPassword,
                                    leadingIcon = MaximIcons.Check,
                                    enabled = passwordInput.isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            AppLockMethod.BIOMETRIC_ONLY -> {
                                MaximPrimaryButton(
                                    text = "Unlock with Biometrics",
                                    onClick = launchBiometricPrompt,
                                    leadingIcon = MaximIcons.Fingerprint,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            AppLockMethod.NONE -> Unit
                        }

                        if (errorMessage != null && lockState.activeMethod != AppLockMethod.PASSWORD) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaximTheme.typography.labelMedium,
                                color = MaximColors.Error,
                                textAlign = TextAlign.Center,
                            )
                        }

                        if (failedAttempts > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Failed attempts: $failedAttempts",
                                style = MaximTheme.typography.labelSmall,
                                color = extendedColors.textTertiary,
                            )
                        }

                        if (canUseBiometrics && lockState.activeMethod != AppLockMethod.BIOMETRIC_ONLY) {
                            Spacer(modifier = Modifier.height(14.dp))
                            MaximSecondaryButton(
                                text = "Use Biometrics",
                                onClick = launchBiometricPrompt,
                                leadingIcon = MaximIcons.Fingerprint,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinDotsIndicator(
    filledCount: Int,
    maxCount: Int,
    hasError: Boolean,
) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(maxCount) { index ->
            val isFilled = index < filledCount
            val dotColor = when {
                hasError -> MaximColors.Error
                isFilled -> extendedColors.cyan
                else -> extendedColors.glassBorder
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (isFilled) dotColor else extendedColors.surfaceLevel1)
                    .border(width = 1.2.dp, color = dotColor, shape = CircleShape),
            )
        }
    }
}

@Composable
private fun PinKeypad(
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onSubmitClick: () -> Unit,
    submitEnabled: Boolean,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        rows.forEach { rowDigits ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowDigits.forEach { digit ->
                    KeypadButton(
                        label = digit,
                        onClick = { onDigitClick(digit) },
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KeypadActionButton(
                icon = MaximIcons.ArrowBack,
                contentDescription = "Backspace",
                onClick = onBackspaceClick,
            )
            KeypadButton(
                label = "0",
                onClick = { onDigitClick("0") },
            )
            KeypadActionButton(
                icon = MaximIcons.Check,
                contentDescription = "Unlock",
                enabled = submitEnabled,
                isPrimary = true,
                onClick = onSubmitClick,
            )
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    onClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(extendedColors.surfaceLevel1.copy(alpha = 0.78f))
            .border(1.dp, extendedColors.glassBorder, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaximTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = extendedColors.textPrimary,
        )
    }
}

@Composable
private fun KeypadActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    isPrimary: Boolean = false,
) {
    val extendedColors = MaximTheme.extendedColors
    val bgColor = when {
        !enabled -> extendedColors.surfaceLevel1.copy(alpha = 0.35f)
        isPrimary -> extendedColors.cyan.copy(alpha = 0.22f)
        else -> extendedColors.surfaceLevel1.copy(alpha = 0.65f)
    }
    val tint = when {
        !enabled -> extendedColors.textDisabled
        isPrimary -> extendedColors.cyan
        else -> extendedColors.textSecondary
    }
    val borderColor = if (isPrimary && enabled) {
        extendedColors.cyan.copy(alpha = 0.65f)
    } else {
        extendedColors.glassBorder
    }

    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
