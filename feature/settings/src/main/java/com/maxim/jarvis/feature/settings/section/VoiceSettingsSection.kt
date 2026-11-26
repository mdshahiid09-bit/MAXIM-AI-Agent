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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.VoiceConfig
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.SettingsViewModel
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector
import com.maxim.jarvis.feature.settings.component.SettingsSlider
import com.maxim.jarvis.feature.settings.component.SettingsTextField
import com.maxim.jarvis.feature.settings.component.SettingsToggle
import kotlin.math.roundToInt

@Composable
fun VoiceSettingsSection(
    uiState: SettingsUiState,
    onSetVoiceConfig: (VoiceConfig) -> Unit,
    onToggleVoiceEnabled: (Boolean) -> Unit,
    onPreviewVoice: (String) -> Unit,
    onStopPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val settings = uiState.settings
    val savedVoiceId = settings.extraPreferences[SettingsViewModel.EXTRA_VOICE_ID] ?: VoiceConfig.DEFAULT_VOICE_ID
    val savedLanguage = settings.extraPreferences[SettingsViewModel.EXTRA_TTS_LANGUAGE] ?: VoiceConfig.DEFAULT_LANGUAGE

    var pitch by remember(settings.speechPitch) { mutableFloatStateOf(settings.speechPitch) }
    var speed by remember(settings.speechRate) { mutableFloatStateOf(settings.speechRate) }
    var volume by remember(settings.voiceVolume) { mutableFloatStateOf(settings.voiceVolume) }
    var emotionIntensity by remember(settings.emotionIntensity) { mutableFloatStateOf(settings.emotionIntensity) }
    var wakeWord by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }

    fun emitConfig(
        voiceId: String = savedVoiceId,
        wakeWordEnabled: Boolean = settings.wakeWordEnabled,
        autoSpeak: Boolean = settings.autoSpeakResponses,
    ) {
        onSetVoiceConfig(
            VoiceConfig(
                voiceId = voiceId,
                pitch = pitch,
                speed = speed,
                volume = volume,
                emotionIntensity = emotionIntensity,
                language = savedLanguage,
                wakeWordEnabled = wakeWordEnabled,
                wakeWord = wakeWord.ifBlank { VoiceConfig.DEFAULT_WAKE_WORD },
                autoSpeakResponses = autoSpeak,
            ),
        )
    }

    val voiceOptions = remember(uiState.availableVoices) {
        val base = listOf(
            SettingsOption(VoiceConfig.DEFAULT_VOICE_ID, "MAXIM (Core)"),
            SettingsOption("kelly_default", "KELLY (Warm)"),
        )
        val deviceVoices = uiState.availableVoices.take(4).map { v ->
            SettingsOption(v.id, v.name.take(22))
        }
        base + deviceVoices
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Voice Synthesis & Wake Word",
            subtitle = "Configure MAXIM/KELLY vocal acoustics and hands-free activation",
        )

        SettingsToggle(
            title = "Enable Voice Pipeline",
            subtitle = "Allow speech input and spoken responses",
            checked = settings.voiceEnabled,
            onCheckedChange = onToggleVoiceEnabled,
            icon = MaximIcons.Mic,
        )

        SettingsSelector(
            title = "Voice Profile",
            subtitle = "Select MAXIM, KELLY, or an installed Android TTS voice",
            options = voiceOptions,
            selectedValue = savedVoiceId,
            onSelect = { emitConfig(voiceId = it) },
            icon = MaximIcons.VolumeUp,
        )

        SettingsSlider(
            title = "Vocal Pitch",
            value = pitch,
            onValueChange = { pitch = it },
            onValueChangeFinished = { emitConfig() },
            valueRange = VoiceConfig.MIN_PITCH..VoiceConfig.MAX_PITCH,
            valueLabel = "%.2fx".format(pitch),
            icon = MaximIcons.Speed,
        )

        SettingsSlider(
            title = "Speaking Speed",
            value = speed,
            onValueChange = { speed = it },
            onValueChangeFinished = { emitConfig() },
            valueRange = VoiceConfig.MIN_SPEED..VoiceConfig.MAX_SPEED,
            valueLabel = "%.2fx".format(speed),
            icon = MaximIcons.Speed,
        )

        SettingsSlider(
            title = "Voice Volume",
            value = volume,
            onValueChange = { volume = it },
            onValueChangeFinished = { emitConfig() },
            valueRange = 0f..1f,
            valueLabel = "${(volume * 100).roundToInt()}%",
            icon = MaximIcons.VolumeUp,
        )

        SettingsSlider(
            title = "Emotion Prosody Intensity",
            subtitle = "How strongly emotional state modulates pitch and pacing",
            value = emotionIntensity,
            onValueChange = { emotionIntensity = it },
            onValueChangeFinished = { emitConfig() },
            valueRange = 0f..1f,
            valueLabel = "${(emotionIntensity * 100).roundToInt()}%",
            icon = MaximIcons.Brain,
        )

        SettingsToggle(
            title = "Auto-Speak AI Responses",
            subtitle = "Read replies aloud automatically in chat",
            checked = settings.autoSpeakResponses,
            onCheckedChange = { emitConfig(autoSpeak = it) },
            icon = MaximIcons.VolumeUp,
        )

        SettingsToggle(
            title = "Wake-Word Detection",
            subtitle = "Listen for your custom activation phrase",
            checked = settings.wakeWordEnabled,
            onCheckedChange = { emitConfig(wakeWordEnabled = it) },
            icon = MaximIcons.Mic,
        )

        if (settings.wakeWordEnabled) {
            SettingsTextField(
                value = wakeWord,
                onValueChange = { wakeWord = it },
                label = "Wake Word",
                placeholder = VoiceConfig.DEFAULT_WAKE_WORD,
                onImeAction = { emitConfig() },
                leadingIcon = MaximIcons.Mic,
            )
        }

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = extendedColors.cyan.copy(alpha = 0.45f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = "Voice Preview",
                style = MaximTheme.typography.titleSmall,
                color = extendedColors.textPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = uiState.ttsCapabilityNotice
                    ?: "Test your current pitch, speed, and voice selection using Android TextToSpeech.",
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MaximPrimaryButton(
                    text = if (uiState.isTtsSpeaking) "Speaking..." else "Preview Voice",
                    leadingIcon = MaximIcons.Play,
                    enabled = !uiState.isTtsSpeaking,
                    onClick = {
                        emitConfig()
                        onPreviewVoice("Hello, I am MAXIM. Voice calibration is online.")
                    },
                    modifier = Modifier.weight(1f),
                )
                if (uiState.isTtsSpeaking) {
                    MaximSecondaryButton(
                        text = "Stop",
                        leadingIcon = MaximIcons.Stop,
                        onClick = onStopPreview,
                    )
                }
            }
        }
    }
}
