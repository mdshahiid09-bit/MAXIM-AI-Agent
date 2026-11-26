package com.maxim.jarvis.core.agent.tool.builtin

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.bool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.int
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.string
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Performs real Android hardware and system controls: camera flashlight, media/ring/alarm volume,
 * battery/network status inspection, and system Settings intents. Never fakes unsupported toggles.
 */
@Singleton
class DeviceControlTool @Inject constructor(
    @ApplicationContext private val context: Context,
) : AgentTool {

    override val name: String = "device_control"
    override val description: String =
        "Control flashlight, adjust audio volume, inspect battery/network status, or open system settings screens."
    override val riskLevel: ToolRiskLevel = ToolRiskLevel.MEDIUM
    override val parametersSchemaJson: String = """
        {
          "type": "object",
          "properties": {
            "action": {
              "type": "string",
              "enum": ["flashlight", "set_volume", "get_volume", "battery_status", "network_status", "open_settings"]
            },
            "enabled": { "type": "boolean" },
            "stream": { "type": "string", "enum": ["media", "ring", "alarm", "notification"] },
            "levelPercent": { "type": "integer", "minimum": 0, "maximum": 100 },
            "settingsTarget": { "type": "string", "enum": ["wifi", "bluetooth", "display", "sound", "battery", "main"] }
          },
          "required": ["action"]
        }
    """.trimIndent()

    override suspend fun execute(argumentsJson: String): ToolResult {
        val args = ToolArgsParser.parseObject(argumentsJson)
        val action = args.string("action")
            ?: return ToolResult.fail("Missing required parameter 'action'.")

        return when (action.lowercase()) {
            "flashlight" -> toggleFlashlight(args.bool("enabled") ?: true)
            "set_volume" -> setVolume(
                streamName = args.string("stream") ?: "media",
                percent = args.int("levelPercent") ?: 50,
            )
            "get_volume" -> getVolume(args.string("stream") ?: "media")
            "battery_status" -> readBatteryStatus()
            "network_status" -> readNetworkStatus()
            "open_settings" -> openSettings(args.string("settingsTarget") ?: "main")
            else -> ToolResult.fail("Unsupported device_control action '$action'.")
        }
    }

    private fun toggleFlashlight(enabled: Boolean): ToolResult {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ToolResult.fail("CameraManager unavailable on this device.")

        return try {
            val flashCameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ToolResult.fail("No camera flash unit available on this device.")

            cameraManager.setTorchMode(flashCameraId, enabled)
            ToolResult.ok("Flashlight turned ${if (enabled) "ON" else "OFF"}.")
        } catch (t: Throwable) {
            ToolResult.fail("Failed to set flashlight: ${t.message}")
        }
    }

    private fun setVolume(streamName: String, percent: Int): ToolResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ToolResult.fail("AudioManager unavailable.")
        val streamType = resolveAudioStream(streamName)
        val max = audioManager.getStreamMaxVolume(streamType)
        val clampedPercent = percent.coerceIn(0, 100)
        val targetIndex = ((max * clampedPercent) / 100f).toInt().coerceIn(0, max)

        return try {
            audioManager.setStreamVolume(streamType, targetIndex, 0)
            ToolResult.ok("Set $streamName volume to $clampedPercent% ($targetIndex/$max).")
        } catch (se: SecurityException) {
            ToolResult.fail("Permission denied modifying $streamName volume (Do Not Disturb policy active): ${se.message}")
        }
    }

    private fun getVolume(streamName: String): ToolResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ToolResult.fail("AudioManager unavailable.")
        val streamType = resolveAudioStream(streamName)
        val current = audioManager.getStreamVolume(streamType)
        val max = audioManager.getStreamMaxVolume(streamType).coerceAtLeast(1)
        val percent = (current * 100) / max
        return ToolResult.ok("$streamName volume is at $percent% ($current/$max).")
    }

    private fun readBatteryStatus(): ToolResult {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            ?: return ToolResult.fail("BatteryManager unavailable.")
        val level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val isCharging = batteryManager.isCharging
        return ToolResult.ok("Battery level: $level% (${if (isCharging) "Charging" else "Not charging"}). Device: ${Build.MODEL}.")
    }

    private fun readNetworkStatus(): ToolResult {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return ToolResult.fail("ConnectivityManager unavailable.")
        val network = cm.activeNetwork
            ?: return ToolResult.ok("Network status: Offline (no active network).")
        val caps = cm.getNetworkCapabilities(network)
            ?: return ToolResult.ok("Network status: Offline (no capabilities).")

        val transports = buildList {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
        }.ifEmpty { listOf("Other") }

        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return ToolResult.ok("Network connected via ${transports.joinToString(", ")} (internet validated: $validated).")
    }

    private fun openSettings(target: String): ToolResult {
        val action = when (target.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ToolResult.ok("Opened system settings ($target).")
        } catch (t: Throwable) {
            ToolResult.fail("Unable to open settings ($target): ${t.message}")
        }
    }

    private fun resolveAudioStream(name: String): Int = when (name.lowercase()) {
        "ring" -> AudioManager.STREAM_RING
        "alarm" -> AudioManager.STREAM_ALARM
        "notification" -> AudioManager.STREAM_NOTIFICATION
        else -> AudioManager.STREAM_MUSIC
    }
}
