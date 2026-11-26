package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.domain.model.ResponseStyle
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector
import com.maxim.jarvis.feature.settings.component.SettingsTextField

@Composable
fun PersonalInfoSection(
    uiState: SettingsUiState,
    onSaveProfile: ((UserProfile) -> UserProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = uiState.userProfile
    var name by remember(profile.name) { mutableStateOf(profile.name) }
    var preferredName by remember(profile.preferredName) { mutableStateOf(profile.preferredName) }
    var email by remember(profile.email) { mutableStateOf(profile.email.orEmpty()) }
    var occupation by remember(profile.occupation) { mutableStateOf(profile.occupation) }
    var bio by remember(profile.bio) { mutableStateOf(profile.bio) }
    var interestsText by remember(profile.interests) { mutableStateOf(profile.interests.joinToString(", ")) }
    var goalsText by remember(profile.goals) { mutableStateOf(profile.goals.joinToString(", ")) }
    var style by remember(profile.communicationStyle) { mutableStateOf(profile.communicationStyle) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Identity",
            subtitle = "How MAXIM addresses and understands you across conversations",
        )

        SettingsTextField(
            value = name,
            onValueChange = { name = it },
            label = "Full Name",
            placeholder = "Your name",
            leadingIcon = MaximIcons.Person,
            imeAction = ImeAction.Next,
        )

        SettingsTextField(
            value = preferredName,
            onValueChange = { preferredName = it },
            label = "Preferred Name / Callsign",
            placeholder = "How MAXIM should address you",
            leadingIcon = MaximIcons.Star,
            imeAction = ImeAction.Next,
        )

        SettingsTextField(
            value = email,
            onValueChange = { email = it },
            label = "Email (Optional)",
            placeholder = "name@example.com",
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        )

        SettingsTextField(
            value = occupation,
            onValueChange = { occupation = it },
            label = "Occupation / Role",
            placeholder = "e.g. Android Engineer, Student, Founder",
            imeAction = ImeAction.Next,
        )

        SettingsTextField(
            value = bio,
            onValueChange = { bio = it },
            label = "Short Bio",
            placeholder = "Background context MAXIM should keep in mind",
            singleLine = false,
            minLines = 3,
            maxLines = 5,
        )

        SettingsTextField(
            value = interestsText,
            onValueChange = { interestsText = it },
            label = "Interests (comma-separated)",
            placeholder = "Kotlin, AI Agents, Robotics, Music",
            singleLine = false,
            minLines = 2,
        )

        SettingsTextField(
            value = goalsText,
            onValueChange = { goalsText = it },
            label = "Current Goals (comma-separated)",
            placeholder = "Ship v2, Learn Rust, Daily workout",
            singleLine = false,
            minLines = 2,
        )

        SettingsSelector(
            title = "Preferred Communication Style",
            options = ResponseStyle.entries.map { SettingsOption(it, it.displayName) },
            selectedValue = style,
            onSelect = { style = it },
            icon = MaximIcons.Chat,
        )

        MaximPrimaryButton(
            text = "Save Personal Profile",
            leadingIcon = MaximIcons.Check,
            onClick = {
                onSaveProfile { current ->
                    current.copy(
                        name = name.trim().ifBlank { "User" },
                        preferredName = preferredName.trim().ifBlank { name.trim().ifBlank { "User" } },
                        email = email.trim().ifBlank { null },
                        occupation = occupation.trim(),
                        bio = bio.trim(),
                        interests = interestsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                        goals = goalsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                        communicationStyle = style,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
