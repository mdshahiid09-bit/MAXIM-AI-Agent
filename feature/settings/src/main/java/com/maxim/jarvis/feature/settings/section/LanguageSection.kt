package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.model.VoiceConfig
import com.maxim.jarvis.feature.settings.SettingsCategoryId
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.SettingsViewModel
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector

@Composable
fun LanguageSection(
    uiState: SettingsUiState,
    onUpdateExtra: (String, String, String) -> Unit,
    onUpdateProfile: ((UserProfile) -> UserProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = uiState.settings.extraPreferences
    val appLanguage = extra[SettingsViewModel.EXTRA_APP_LANGUAGE] ?: "en"
    val sttLanguage = extra[SettingsViewModel.EXTRA_STT_LANGUAGE] ?: "en-IN"
    val ttsLanguage = extra[SettingsViewModel.EXTRA_TTS_LANGUAGE] ?: VoiceConfig.DEFAULT_LANGUAGE

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Assistant & Speech Languages",
            subtitle = "Configure conversation language, Hinglish support, STT, and TTS locales",
        )

        SettingsSelector(
            title = "Primary Conversation Language",
            subtitle = "Guides MAXIM's default reply language and persona tone",
            options = listOf(
                SettingsOption("en", "English"),
                SettingsOption("hi", "Hindi (हिन्दी)"),
                SettingsOption("hinglish", "Hinglish"),
            ),
            selectedValue = appLanguage,
            onSelect = { lang ->
                onUpdateExtra(SettingsCategoryId.LANGUAGE, SettingsViewModel.EXTRA_APP_LANGUAGE, lang)
                onUpdateProfile { it.copy(preferredLanguage = lang) }
            },
            icon = MaximIcons.Language,
        )

        SettingsSelector(
            title = "Speech-to-Text (STT) Locale",
            subtitle = "Language model used for microphone voice recognition",
            options = listOf(
                SettingsOption("en-US", "English (US)"),
                SettingsOption("en-IN", "English (India)"),
                SettingsOption("hi-IN", "Hindi (India)"),
                SettingsOption("en-GB", "English (UK)"),
            ),
            selectedValue = sttLanguage,
            onSelect = { locale ->
                onUpdateExtra(SettingsCategoryId.LANGUAGE, SettingsViewModel.EXTRA_STT_LANGUAGE, locale)
            },
            icon = MaximIcons.Mic,
        )

        SettingsSelector(
            title = "Text-to-Speech (TTS) Locale",
            subtitle = "Pronunciation locale for spoken assistant responses",
            options = listOf(
                SettingsOption("en-US", "English (US)"),
                SettingsOption("en-IN", "English (India)"),
                SettingsOption("hi-IN", "Hindi (India)"),
                SettingsOption("en-GB", "English (UK)"),
            ),
            selectedValue = ttsLanguage,
            onSelect = { locale ->
                onUpdateExtra(SettingsCategoryId.LANGUAGE, SettingsViewModel.EXTRA_TTS_LANGUAGE, locale)
            },
            icon = MaximIcons.VolumeUp,
        )
    }
}
