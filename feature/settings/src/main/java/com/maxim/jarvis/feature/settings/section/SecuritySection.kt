package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.security.AppLockManager
import com.maxim.jarvis.core.security.BiometricHelper
import com.maxim.jarvis.core.security.BiometricStatus
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector
import com.maxim.jarvis.feature.settings.component.SettingsTextField
import com.maxim.jarvis.feature.settings.component.SettingsToggle

@Composable
fun SecuritySection(
    uiState: SettingsUiState,
    biometricHelper: BiometricHelper,
    onSetPin: (String) -> Boolean,
    onSetPassword: (String) -> Boolean,
    onSetBiometric: (Boolean) -> Unit,
    onSetLockTimeoutMs: (Long) -> Unit,
    onClearAllLocks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val context = LocalContext.current
    val lockState = uiState.appLockState

    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var passwordInput by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var biometricTestFeedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "App Lock & Biometrics",
            subtitle = "Protect MAXIM with salted PBKDF2 PIN/password hashes and device biometrics",
        )

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (lockState.isEnabled) {
                extendedColors.success.copy(alpha = 0.5f)
            } else {
                extendedColors.glassBorder
            },
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = if (lockState.isEnabled) "App Lock Active" else "App Lock Disabled",
                style = MaximTheme.typography.titleMedium,
                color = if (lockState.isEnabled) extendedColors.success else extendedColors.textPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Method: ${lockState.activeMethod.name} • PIN: ${if (lockState.hasPin) "Set" else "None"} • Password: ${if (lockState.hasPassword) "Set" else "None"}",
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
        }

        SettingsToggle(
            title = "Biometric Unlock",
            subtitle = when (uiState.biometricStatus) {
                BiometricStatus.AVAILABLE -> "Fingerprint / Face unlock ready"
                BiometricStatus.NONE_ENROLLED -> "No biometrics enrolled in Android Settings"
                BiometricStatus.NO_HARDWARE -> "No biometric sensor on this device"
                else -> "Status: ${uiState.biometricStatus.name}"
            },
            checked = lockState.isBiometricEnabled,
            enabled = uiState.biometricStatus == BiometricStatus.AVAILABLE || lockState.isBiometricEnabled,
            onCheckedChange = { enabled ->
                if (!enabled) {
                    onSetBiometric(false)
                } else {
                    val activity = context as? FragmentActivity
                    if (activity != null && biometricHelper.canAuthenticate()) {
                        biometricHelper.authenticate(
                            activity = activity,
                            title = "Enable Biometric Lock",
                            subtitle = "Verify your identity to enable biometric unlock",
                            onSuccess = {
                                biometricTestFeedback = "Biometric verified"
                                onSetBiometric(true)
                            },
                            onError = { err ->
                                biometricTestFeedback = err
                            },
                        )
                    } else {
                        onSetBiometric(true)
                    }
                }
            },
            icon = MaximIcons.Fingerprint,
        )

        if (!biometricTestFeedback.isNullOrBlank()) {
            Text(
                text = biometricTestFeedback.orEmpty(),
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.cyan,
            )
        }

        SettingsTextField(
            value = pinInput,
            onValueChange = {
                pinInput = it.filter(Char::isDigit).take(AppLockManager.MAX_PIN_LENGTH)
                pinError = null
            },
            label = if (lockState.hasPin) "Change Numeric PIN" else "Set Numeric PIN",
            placeholder = "${AppLockManager.MIN_PIN_LENGTH}-${AppLockManager.MAX_PIN_LENGTH} digits",
            errorText = pinError,
            keyboardType = KeyboardType.NumberPassword,
            visualTransformation = PasswordVisualTransformation(),
            leadingIcon = MaximIcons.Lock,
        )

        MaximPrimaryButton(
            text = if (lockState.hasPin) "Update PIN" else "Save PIN",
            leadingIcon = MaximIcons.Check,
            onClick = {
                if (pinInput.length < AppLockManager.MIN_PIN_LENGTH) {
                    pinError = "PIN must be at least ${AppLockManager.MIN_PIN_LENGTH} digits"
                } else if (onSetPin(pinInput)) {
                    pinInput = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        SettingsTextField(
            value = passwordInput,
            onValueChange = {
                passwordInput = it
                passwordError = null
            },
            label = if (lockState.hasPassword) "Change Alphanumeric Password" else "Set Alphanumeric Password",
            placeholder = "Minimum ${AppLockManager.MIN_PASSWORD_LENGTH} characters",
            errorText = passwordError,
            keyboardType = KeyboardType.Password,
            visualTransformation = PasswordVisualTransformation(),
            leadingIcon = MaximIcons.Security,
        )

        MaximSecondaryButton(
            text = if (lockState.hasPassword) "Update Password" else "Save Password",
            leadingIcon = MaximIcons.Check,
            onClick = {
                if (passwordInput.length < AppLockManager.MIN_PASSWORD_LENGTH) {
                    passwordError = "Password must be at least ${AppLockManager.MIN_PASSWORD_LENGTH} characters"
                } else if (onSetPassword(passwordInput)) {
                    passwordInput = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        SettingsSelector(
            title = "Auto-Lock Timeout",
            subtitle = "Grace period after leaving MAXIM before requiring unlock",
            options = listOf(
                SettingsOption(0L, "Immediately"),
                SettingsOption(30_000L, "30 sec"),
                SettingsOption(60_000L, "1 min"),
                SettingsOption(300_000L, "5 min"),
            ),
            selectedValue = lockState.lockTimeoutMs,
            onSelect = onSetLockTimeoutMs,
            icon = MaximIcons.History,
        )

        if (lockState.isEnabled) {
            Row(modifier = Modifier.fillMaxWidth()) {
                MaximSecondaryButton(
                    text = "Disable All App Locks",
                    leadingIcon = MaximIcons.Delete,
                    borderColor = MaximTheme.colorScheme.error,
                    onClick = onClearAllLocks,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
