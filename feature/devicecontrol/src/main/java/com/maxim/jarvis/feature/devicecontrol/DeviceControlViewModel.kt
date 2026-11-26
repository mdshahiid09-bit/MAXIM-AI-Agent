package com.maxim.jarvis.feature.devicecontrol

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.agent.accessibility.AccessibilityController
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.common.formatFileSize
import com.maxim.jarvis.core.permissions.MaximPermission
import com.maxim.jarvis.core.permissions.PermissionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Snapshot of real device battery telemetry.
 */
data class BatteryTelemetry(
    val levelPercent: Int = 0,
    val isCharging: Boolean = false,
    val temperatureCelsius: Float? = null,
    val statusLabel: String = "Unknown",
)

/**
 * Snapshot of real device network telemetry.
 */
data class NetworkTelemetry(
    val isConnected: Boolean = false,
    val transportSummary: String = "Offline",
    val isValidatedInternet: Boolean = false,
)

/**
 * Snapshot of real device RAM, storage, and build information.
 */
data class SystemTelemetry(
    val deviceName: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    val androidVersion: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    val hardwareBoard: String = Build.HARDWARE,
    val availableRam: String = "--",
    val totalRam: String = "--",
    val freeStorage: String = "--",
    val totalStorage: String = "--",
)

/**
 * Real Bluetooth adapter state.
 */
enum class BluetoothStatus(val label: String) {
    On("Enabled"),
    Off("Disabled"),
    Transitioning("Updating..."),
    PermissionRequired("Permission Needed"),
    Unavailable("Unavailable"),
}

/**
 * Real audio stream volume state.
 */
data class VolumeStreamState(
    val streamType: Int,
    val label: String,
    val current: Int,
    val max: Int,
    val percent: Int,
)

/**
 * Launchable installed application entry from [PackageManager].
 */
data class InstalledAppItem(
    val label: String,
    val packageName: String,
    val isSystemApp: Boolean,
)

/**
 * Honest Shizuku package & bridge status.
 */
data class ShizukuStatus(
    val isInstalled: Boolean = false,
    val statusLabel: String = "Not Installed",
    val detail: String = "Shizuku app (moe.shizuku.privileged.api) is not installed on this device.",
)

/**
 * Immutable UI state for [DeviceControlScreen].
 */
data class DeviceControlUiState(
    val isFlashlightAvailable: Boolean = false,
    val isFlashlightOn: Boolean = false,
    val bluetoothStatus: BluetoothStatus = BluetoothStatus.Unavailable,
    val battery: BatteryTelemetry = BatteryTelemetry(),
    val network: NetworkTelemetry = NetworkTelemetry(),
    val system: SystemTelemetry = SystemTelemetry(),
    val volumeStreams: List<VolumeStreamState> = emptyList(),
    val ringerModeLabel: String = "Normal",
    val isAccessibilityBridgeConnected: Boolean = false,
    val isAccessibilitySystemEnabled: Boolean = false,
    val shizukuStatus: ShizukuStatus = ShizukuStatus(),
    val installedApps: List<InstalledAppItem> = emptyList(),
    val filteredApps: List<InstalledAppItem> = emptyList(),
    val appSearchQuery: String = "",
    val isLoadingApps: Boolean = true,
    val actionFeedback: String? = null,
)

/**
 * Reads real Android hardware, connectivity, battery, audio, accessibility, Shizuku,
 * and installed application state, and executes real system actions without faking unsupported toggles.
 */
@HiltViewModel
class DeviceControlViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accessibilityController: AccessibilityController,
    private val permissionManager: PermissionManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeviceControlUiState())
    val uiState: StateFlow<DeviceControlUiState> = _uiState.asStateFlow()

    private val cameraManager: CameraManager? =
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private var flashCameraId: String? = null

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == flashCameraId) {
                _uiState.update { it.copy(isFlashlightOn = enabled) }
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == flashCameraId) {
                _uiState.update { it.copy(isFlashlightOn = false) }
            }
        }
    }

    init {
        initFlashlightSensor()
        observeAccessibilityState()
        refreshAll()
    }

    private fun initFlashlightSensor() {
        val cm = cameraManager ?: return
        try {
            val id = cm.cameraIdList.firstOrNull { camId ->
                cm.getCameraCharacteristics(camId)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            flashCameraId = id
            _uiState.update { it.copy(isFlashlightAvailable = id != null) }
            if (id != null) {
                cm.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            }
        } catch (t: Throwable) {
            Timber.w(t, "Unable to inspect camera flash hardware")
            _uiState.update { it.copy(isFlashlightAvailable = false) }
        }
    }

    private fun observeAccessibilityState() {
        viewModelScope.launch {
            accessibilityController.isServiceConnected.collect { connected ->
                _uiState.update {
                    it.copy(
                        isAccessibilityBridgeConnected = connected,
                        isAccessibilitySystemEnabled = permissionManager.isGranted(MaximPermission.Accessibility),
                    )
                }
            }
        }
    }

    /**
     * Refreshes all live hardware, battery, network, volume, accessibility, Shizuku, and app list data.
     */
    fun refreshAll() {
        refreshLiveTelemetry()
        loadInstalledApps()
    }

    /**
     * Refreshes lightweight device telemetry (battery, network, Bluetooth, volume, storage, accessibility, Shizuku).
     */
    fun refreshLiveTelemetry() {
        val battery = readBatteryTelemetry()
        val network = readNetworkTelemetry()
        val system = readSystemTelemetry()
        val bluetooth = readBluetoothStatus()
        val (volumes, ringerLabel) = readAudioState()
        val accessibilitySystem = permissionManager.isGranted(MaximPermission.Accessibility)
        val shizuku = readShizukuStatus()

        _uiState.update {
            it.copy(
                battery = battery,
                network = network,
                system = system,
                bluetoothStatus = bluetooth,
                volumeStreams = volumes,
                ringerModeLabel = ringerLabel,
                isAccessibilitySystemEnabled = accessibilitySystem,
                isAccessibilityBridgeConnected = accessibilityController.isServiceConnected.value,
                shizukuStatus = shizuku,
            )
        }
    }

    /**
     * Toggles the real device camera torch via [CameraManager.setTorchMode].
     */
    fun toggleFlashlight() {
        val cm = cameraManager
        val camId = flashCameraId
        if (cm == null || camId == null) {
            postFeedback("No camera flash hardware available on this device.")
            return
        }
        val target = !_uiState.value.isFlashlightOn
        try {
            cm.setTorchMode(camId, target)
            _uiState.update { it.copy(isFlashlightOn = target) }
        } catch (t: Throwable) {
            Timber.w(t, "Failed to toggle flashlight")
            postFeedback("Unable to toggle flashlight: ${t.message ?: "hardware busy"}")
        }
    }

    /**
     * Adjusts a real Android audio stream volume using [AudioManager.setStreamVolume].
     */
    fun setVolumePercent(streamType: Int, percent: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager == null) {
            postFeedback("AudioManager is unavailable on this device.")
            return
        }
        val clamped = percent.coerceIn(0, 100)
        val max = audioManager.getStreamMaxVolume(streamType).coerceAtLeast(1)
        val targetIndex = ((max * clamped) / 100f).toInt().coerceIn(0, max)

        try {
            audioManager.setStreamVolume(streamType, targetIndex, 0)
            val (volumes, ringerLabel) = readAudioState()
            _uiState.update {
                it.copy(
                    volumeStreams = volumes,
                    ringerModeLabel = ringerLabel,
                )
            }
        } catch (se: SecurityException) {
            postFeedback("Blocked by Do Not Disturb policy. Grant DND access in Sound Settings to change ring volume.")
        } catch (t: Throwable) {
            postFeedback("Failed to adjust volume: ${t.message}")
        }
    }

    /**
     * Opens a real Android System Settings panel (Wi-Fi, Bluetooth, Display, Sound, Battery, etc.).
     */
    fun openSystemSettings(action: String, label: String) {
        try {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (t: Throwable) {
            Timber.w(t, "Unable to open settings action=%s", action)
            postFeedback("$label settings screen is unavailable on this device.")
        }
    }

    /**
     * Opens Android's Accessibility Settings so the user can enable MAXIM's Accessibility Service.
     */
    fun openAccessibilitySettings() {
        val opened = permissionManager.openSettings(MaximPermission.Accessibility)
        if (!opened) {
            postFeedback("Unable to open Accessibility Settings.")
        }
    }

    /**
     * Opens the Shizuku app if installed on this device.
     */
    fun openShizukuApp() {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launchIntent == null) {
            postFeedback("Shizuku is not installed on this device.")
            return
        }
        try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        } catch (t: Throwable) {
            postFeedback("Unable to open Shizuku: ${t.message}")
        }
    }

    /**
     * Launches an installed application via [PackageManager.getLaunchIntentForPackage].
     */
    fun launchApp(app: InstalledAppItem) {
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
        if (intent == null) {
            postFeedback("${app.label} has no launchable activity.")
            return
        }
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (t: Throwable) {
            postFeedback("Failed to launch ${app.label}: ${t.message}")
        }
    }

    /**
     * Opens Android's App Info screen for [app].
     */
    fun openAppInfo(app: InstalledAppItem) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", app.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (t: Throwable) {
            postFeedback("Unable to open App Info for ${app.label}.")
        }
    }

    fun onAppSearchQueryChanged(query: String) {
        _uiState.update { state ->
            state.copy(
                appSearchQuery = query,
                filteredApps = filterApps(state.installedApps, query),
            )
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(actionFeedback = null) }
    }

    private fun postFeedback(message: String) {
        _uiState.update { it.copy(actionFeedback = message) }
    }

    private fun loadInstalledApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = withContext(ioDispatcher) {
                val pm = context.packageManager
                val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolved = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
                resolved
                    .distinctBy { it.activityInfo.packageName }
                    .map { info ->
                        val appInfo = info.activityInfo.applicationInfo
                        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        InstalledAppItem(
                            label = info.loadLabel(pm).toString().ifBlank { info.activityInfo.packageName },
                            packageName = info.activityInfo.packageName,
                            isSystemApp = isSystem,
                        )
                    }
                    .sortedBy { it.label.lowercase() }
            }
            _uiState.update { state ->
                state.copy(
                    installedApps = apps,
                    filteredApps = filterApps(apps, state.appSearchQuery),
                    isLoadingApps = false,
                )
            }
        }
    }

    private fun filterApps(apps: List<InstalledAppItem>, query: String): List<InstalledAppItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return apps
        return apps.filter {
            it.label.contains(trimmed, ignoreCase = true) ||
                it.packageName.contains(trimmed, ignoreCase = true)
        }
    }

    private fun readBatteryTelemetry(): BatteryTelemetry {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val levelFromIntent = intent?.let {
            val level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) (level * 100) / scale else null
        }
        val level = levelFromIntent
            ?: batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100)
            ?: 0

        val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING ||
            statusInt == BatteryManager.BATTERY_STATUS_FULL ||
            batteryManager?.isCharging == true

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempC = if (tempTenths != null && tempTenths != Int.MIN_VALUE) tempTenths / 10f else null

        val statusLabel = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> if (isCharging) "Charging" else "On Battery"
        }

        return BatteryTelemetry(
            levelPercent = level,
            isCharging = isCharging,
            temperatureCelsius = tempC,
            statusLabel = statusLabel,
        )
    }

    private fun readNetworkTelemetry(): NetworkTelemetry {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkTelemetry()
        val network = cm.activeNetwork ?: return NetworkTelemetry()
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkTelemetry()

        val transports = buildList {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
        }.ifEmpty { listOf("Connected") }

        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return NetworkTelemetry(
            isConnected = true,
            transportSummary = transports.joinToString(" • "),
            isValidatedInternet = validated,
        )
    }

    private fun readSystemTelemetry(): SystemTelemetry {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo().also { info ->
            activityManager?.getMemoryInfo(info)
        }
        val statFs = StatFs(context.filesDir.absolutePath)
        return SystemTelemetry(
            deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            hardwareBoard = Build.HARDWARE,
            availableRam = memInfo.availMem.formatFileSize(),
            totalRam = memInfo.totalMem.formatFileSize(),
            freeStorage = statFs.availableBytes.formatFileSize(),
            totalStorage = statFs.totalBytes.formatFileSize(),
        )
    }

    @SuppressLint("MissingPermission")
    private fun readBluetoothStatus(): BluetoothStatus {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter ?: return BluetoothStatus.Unavailable
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !permissionManager.isGranted(MaximPermission.Bluetooth)
        ) {
            return BluetoothStatus.PermissionRequired
        }
        return try {
            when (adapter.state) {
                BluetoothAdapter.STATE_ON -> BluetoothStatus.On
                BluetoothAdapter.STATE_OFF -> BluetoothStatus.Off
                BluetoothAdapter.STATE_TURNING_ON,
                BluetoothAdapter.STATE_TURNING_OFF -> BluetoothStatus.Transitioning
                else -> BluetoothStatus.Off
            }
        } catch (_: SecurityException) {
            BluetoothStatus.PermissionRequired
        }
    }

    private fun readAudioState(): Pair<List<VolumeStreamState>, String> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return emptyList<VolumeStreamState>() to "Unknown"

        val specs = listOf(
            AudioManager.STREAM_MUSIC to "Media",
            AudioManager.STREAM_RING to "Ring",
            AudioManager.STREAM_ALARM to "Alarm",
        )
        val streams = specs.map { (type, label) ->
            val current = audioManager.getStreamVolume(type)
            val max = audioManager.getStreamMaxVolume(type).coerceAtLeast(1)
            VolumeStreamState(
                streamType = type,
                label = label,
                current = current,
                max = max,
                percent = (current * 100) / max,
            )
        }
        val ringer = when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Normal"
        }
        return streams to ringer
    }

    private fun readShizukuStatus(): ShizukuStatus {
        return try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            ShizukuStatus(
                isInstalled = true,
                statusLabel = "Installed (Not Bound)",
                detail = "Shizuku is installed. Privileged shell commands require explicit Shizuku binder permission and a running Shizuku service.",
            )
        } catch (_: PackageManager.NameNotFoundException) {
            ShizukuStatus(
                isInstalled = false,
                statusLabel = "Not Installed",
                detail = "Shizuku (moe.shizuku.privileged.api) is not installed. MAXIM uses standard Android APIs and Accessibility instead.",
            )
        }
    }

    override fun onCleared() {
        try {
            cameraManager?.unregisterTorchCallback(torchCallback)
        } catch (_: Throwable) {
        }
        super.onCleared()
    }

    companion object {
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    }
}
