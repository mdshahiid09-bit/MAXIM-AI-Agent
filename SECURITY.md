# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| `1.0.x` | Yes |

## Security Architecture

### 1. Local Credential & Secret Storage
- **Android Keystore & EncryptedSharedPreferences:** API keys, provider tokens, and sensitive local configuration are encrypted on-device using AndroidX Security Crypto (`EncryptedSharedPreferences` backed by `MasterKey` in the Android Keystore).
- **No Cloud Key Sync:** MAXIM disables automatic cloud backup (`android:allowBackup="false"`) so encrypted preferences and local database files are not uploaded to Google Drive backup.
- **Zero Cleartext Traffic:** `android:usesCleartextTraffic="false"` is enforced in `AndroidManifest.xml` for release and debug builds; all remote provider and GitHub release traffic uses HTTPS/TLS.

### 2. App Lock & Biometric Protection
- **PBKDF2-HMAC-SHA256 Hashing:** Local PIN and password locks are hashed with a per-credential random salt using PBKDF2-HMAC-SHA256 and verified in constant time via `CryptoManager` and `AppLockManager`.
- **Biometric Unlock:** Optional hardware-backed biometric unlock is integrated through AndroidX `BiometricPrompt` (`BiometricHelper`) with configurable background lock timeout.

### 3. Client-Side API Key Trade-offs (BYOK vs. Commercial Deployment)
- MAXIM is designed as a **Bring Your Own Key (BYOK)** personal AI assistant. API keys configured by the user are stored locally on the user's device and sent directly from the Android client to the selected AI provider over HTTPS.
- **Commercial / Multi-User Recommendation:** If you fork or deploy MAXIM for a multi-user or commercial product, **do not** distribute shared or proprietary API keys inside the APK or client configuration. Route client requests through an authenticated backend proxy (`/api/*`) that holds provider secrets in server-side environment variables and enforces rate limiting and user authentication.

### 4. APK Signature & SHA-256 Verification
- Every official GitHub Release (`mdshahiid09-bit/MAXIM-AI-Agent`) publishes:
  - `MAXIM-vX.Y.Z-release.apk` (signed)
  - `MAXIM-vX.Y.Z-debug.apk`
  - `sha256sums.txt`
- **In-App Update Verification:** `UpdateManager` and `ApkValidator` verify downloaded update APKs against the expected SHA-256 checksum (when provided in release metadata) and package signature before launching the Android package installer.
- **Manual Verification:**
  ```bash
  sha256sum -c sha256sums.txt
  apksigner verify --print-certs MAXIM-vX.Y.Z-release.apk
  ```
- **Note on Signing Keys:** If `SIGNING_KEY_BASE64` is not configured in GitHub repository secrets, the CI workflow signs the release APK with an ephemeral CI keystore. For production releases that support seamless in-place upgrades across versions, configure `SIGNING_KEY_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` in GitHub Actions secrets.

### 5. Permissions & Privileged Integrations Transparency
MAXIM requests runtime and special permissions strictly for user-initiated capabilities:
- **Microphone (`RECORD_AUDIO`, `FOREGROUND_SERVICE_MICROPHONE`):** Voice assistant pipeline and speech capture.
- **Accessibility Service (`BIND_ACCESSIBILITY_SERVICE`):** Optional on-screen automation and UI interaction when explicitly enabled by the user in Android Accessibility Settings.
- **Notification Listener (`BIND_NOTIFICATION_LISTENER_SERVICE`):** Optional notification triage and voice readouts when explicitly enabled by the user.
- **Shizuku Integration:** Optional privileged ADB-level device control when the user installs and authorizes Shizuku on their device; MAXIM never attempts to bypass Android's permission model or root/exploit the device.
- **Install Packages (`REQUEST_INSTALL_PACKAGES`):** Used exclusively by the Update Center for user-confirmed self-updates.

## Reporting a Vulnerability

If you discover a security vulnerability in MAXIM:
1. **Do not** open a public GitHub issue with exploit details.
2. Open a private GitHub Security Advisory on `mdshahiid09-bit/MAXIM-AI-Agent` (or contact the maintainer privately).
3. Include steps to reproduce, affected module(s), and potential impact. We will acknowledge reports promptly and coordinate a fix before public disclosure.
