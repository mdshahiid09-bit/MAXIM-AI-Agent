# MAXIM — Native Android AI Agent (`mdshahiid09-bit/MAXIM-AI-Agent`)

MAXIM is a full-stack, offline-first native Android AI assistant built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Hilt**, **Room**, and **Navigation Compose**. It combines multi-provider LLM chat, customizable AI personas (including **MAXIM** and **KELLY**), a voice assistant pipeline, memory management, coding & research workspaces, sandboxed terminal tools, device automation (Accessibility & optional Shizuku), and a built-in GitHub Releases Update Center.

---

## Key Features

- **Multi-Provider AI Engine:** Configure OpenAI, Anthropic, Google Gemini, Groq, OpenRouter, or custom OpenAI-compatible endpoints with encrypted local API key storage.
- **Personas & Companion Modes:** Built-in **MAXIM** (confident, witty Hinglish/English assistant) and **KELLY** (warm, supportive companion with configurable guardrails) plus custom persona creation, per-persona instructions, and voice tuning.
- **Voice Assistant:** Hands-free speech pipeline with `VoiceForegroundService`, wake-word/listening states, and TTS configuration.
- **Memory & Privacy Controls:** Long-term and short-term structured memory with category filtering, JSON export/import, sensitive data redaction, and one-tap data wipe.
- **Specialized Workspaces:**
  - **Chat & Dashboard:** Quick actions, streaming responses, and conversation history.
  - **Coding & Research:** Dedicated developer and web-research agent workflows.
  - **Terminal & Files:** Sandboxed command runner and local file browser.
  - **Device Control:** Runtime permission management, Accessibility automation, Notification Listener triage, and optional Shizuku integration.
  - **Downloads & Activity:** Foreground download manager (`DownloadForegroundService`) and execution audit log.
- **Security & App Lock:** Android Keystore-backed `EncryptedSharedPreferences`, PBKDF2-HMAC-SHA256 PIN/password lock, and `BiometricPrompt` authentication.
- **Self-Update Center:** Checks `mdshahiid09-bit/MAXIM-AI-Agent` GitHub Releases, supports mandatory update gating (`ForcedUpdateScreen`), verifies APK integrity (`ApkValidator`), and launches the system installer.

---

## Architecture & Module Map

MAXIM follows **Clean Architecture + MVVM / Unidirectional Data Flow (UDF)** across **34 Gradle modules**:

| Layer | Modules |
| --- | --- |
| **Application** | `:app` (`MainActivity`, `MainViewModel`, `MaximApplication`, `MaximScaffold`, foreground services, receivers) |
| **Domain & Data** | `:domain` (models, repository contracts, use cases), `:data` (repository implementations, mappers) |
| **Core** | `:core:common`, `:core:designsystem`, `:core:database`, `:core:network`, `:core:security`, `:core:permissions`, `:core:navigation`, `:core:notifications`, `:core:downloads`, `:core:updates`, `:core:voice`, `:core:memory`, `:core:agent`, `:core:automation`, `:core:integrations` |
| **Features** | `:feature:onboarding`, `:feature:dashboard`, `:feature:chat`, `:feature:personas`, `:feature:settings`, `:feature:providers`, `:feature:voiceassistant`, `:feature:devicecontrol`, `:feature:terminal`, `:feature:coding`, `:feature:research`, `:feature:files`, `:feature:downloads`, `:feature:updatecenter`, `:feature:memory`, `:feature:activity`, `:feature:privacy` |

---

## Setup & AI Providers

1. Install MAXIM (`MAXIM-vX.Y.Z-release.apk` or `MAXIM-vX.Y.Z-debug.apk`).
2. Complete the **Onboarding** flow (profile name, theme, default persona, optional provider setup).
3. Open **Settings → AI Providers** to add an API key for your preferred provider (stored locally via `EncryptedSharedPreferences`).
4. Choose or customize your active persona in **Personas**.

---

## Permissions & Privileged Integrations

All sensitive permissions are optional and requested only when you use the corresponding feature:
- **Microphone (`RECORD_AUDIO`):** Required for Voice Assistant speech input.
- **Notifications (`POST_NOTIFICATIONS`):** Foreground service status, download progress, reminders, and update alerts.
- **Accessibility Service (`MaximAccessibilityService`):** Must be manually enabled in Android **Settings → Accessibility** for screen automation.
- **Notification Listener (`MaximNotificationListenerService`):** Must be manually enabled in **Settings → Notification access** for notification triage.
- **Shizuku:** Optional third-party bridge for advanced ADB-level actions; requires the Shizuku app to be running and authorized by the user.
- **Biometrics (`USE_BIOMETRIC`):** Optional app-lock unlock via fingerprint/face.

---

## Building from Source

### Prerequisites
- **JDK 17** (Temurin recommended)
- **Android SDK** (`compileSdk = 35`, `minSdk = 28`, `targetSdk = 35`)
- **Gradle 8.11.1** (or `./gradlew` once `gradle/wrapper/gradle-wrapper.jar` is bootstrapped)

### Commands
```bash
# Bootstrap Gradle wrapper JAR if not present
gradle wrapper --gradle-version 8.11.1

# Build Debug APK
./gradlew assembleDebug

# Run Unit Tests
./gradlew testDebugUnitTest

# Run Android Lint
./gradlew lintDebug

# Build Unsigned Release APK
./gradlew assembleRelease
```

---

## CI/CD, Releases & Signing

GitHub Actions workflows live in `.github/workflows/`:
- **`build.yml`:** Builds the debug APK, runs `testDebugUnitTest`, builds & signs the release APK, generates `sha256sums.txt`, and publishes GitHub Releases automatically when a `v*` tag is pushed.
- **`lint.yml`:** Runs `lintDebug` on pushes and pull requests to `main`.

### Configuring Production Release Signing
To sign release APKs with your persistent keystore in GitHub Actions, add these repository secrets:
- `SIGNING_KEY_BASE64`: Base64-encoded `.jks` keystore (`base64 -w 0 release.jks`)
- `KEYSTORE_PASSWORD`: Keystore password
- `KEY_ALIAS`: Key alias
- `KEY_PASSWORD`: Key password

If `SIGNING_KEY_BASE64` is not set, `build.yml` generates a fallback CI keystore so the release APK remains installable, though persistent signing secrets are required for in-place upgrades across releases.

---

## Known Limitations

- **Client-Side BYOK Model:** Provider API keys live on the device; commercial multi-user deployments should proxy requests through a backend server.
- **Wrapper JAR:** `gradle/wrapper/gradle-wrapper.jar` is not committed as a binary blob; CI uses `gradle/actions/setup-gradle@v4` (`8.11.1`), and local developers can run `gradle wrapper --gradle-version 8.11.1` if needed.
- **Device-Specific Capabilities:** Shizuku and Accessibility automation depend on OEM Android restrictions and explicit user opt-in.

---

## License

MAXIM is released under the [MIT License](LICENSE).
