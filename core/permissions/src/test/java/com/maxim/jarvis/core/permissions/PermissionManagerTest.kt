package com.maxim.jarvis.core.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionManagerTest {

    @Test
    fun `every MaximPermission has non-blank title and description`() {
        val manager = createManager()
        MaximPermission.entries.forEach { permission ->
            assertTrue(
                "Missing display name for $permission",
                manager.getDisplayName(permission).isNotBlank(),
            )
            assertTrue(
                "Missing description for $permission",
                manager.getDescription(permission).isNotBlank(),
            )
        }
    }

    @Test
    fun `runtime permissions map accurately across API 28, API 31, and API 33`() {
        assertEquals(
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
            PermissionManager.runtimePermissionsForSdk(MaximPermission.Storage, Build.VERSION_CODES.P),
        )
        assertEquals(
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            PermissionManager.runtimePermissionsForSdk(MaximPermission.Storage, Build.VERSION_CODES.Q),
        )
        assertEquals(
            listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
            ),
            PermissionManager.runtimePermissionsForSdk(MaximPermission.Storage, Build.VERSION_CODES.TIRAMISU),
        )

        assertTrue(
            PermissionManager.runtimePermissionsForSdk(MaximPermission.Bluetooth, Build.VERSION_CODES.P).isEmpty(),
        )
        assertEquals(
            listOf(Manifest.permission.BLUETOOTH_CONNECT),
            PermissionManager.runtimePermissionsForSdk(MaximPermission.Bluetooth, Build.VERSION_CODES.S),
        )

        assertTrue(
            PermissionManager.runtimePermissionsForSdk(MaximPermission.Notifications, Build.VERSION_CODES.R).isEmpty(),
        )
        assertEquals(
            listOf(Manifest.permission.POST_NOTIFICATIONS),
            PermissionManager.runtimePermissionsForSdk(MaximPermission.Notifications, Build.VERSION_CODES.TIRAMISU),
        )
    }

    @Test
    fun `status transitions cover not requested, denied with rationale, permanently denied, and granted`() {
        val granted = mutableSetOf<String>()
        val rationaleSet = mutableSetOf<String>()
        val activity = mockk<Activity>(relaxed = true)

        val manager = createManager(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            grantedRuntimePerms = granted,
            rationalePerms = rationaleSet,
        )

        // Initial state -> NOT_REQUESTED
        assertEquals(PermissionStatus.NOT_REQUESTED, manager.getStatus(MaximPermission.Microphone, activity))
        assertFalse(manager.isGranted(MaximPermission.Microphone))
        assertFalse(manager.shouldShowRationale(MaximPermission.Microphone, activity))

        // First denial with rationale active -> DENIED
        manager.markRequested(MaximPermission.Microphone)
        rationaleSet.add(Manifest.permission.RECORD_AUDIO)
        assertTrue(manager.shouldShowRationale(MaximPermission.Microphone, activity))
        assertEquals(PermissionStatus.DENIED, manager.getStatus(MaximPermission.Microphone, activity))

        // Second denial ("Don't ask again") -> rationale turns false -> PERMANENTLY_DENIED
        rationaleSet.remove(Manifest.permission.RECORD_AUDIO)
        assertFalse(manager.shouldShowRationale(MaximPermission.Microphone, activity))
        assertEquals(PermissionStatus.PERMANENTLY_DENIED, manager.getStatus(MaximPermission.Microphone, activity))

        // Granted -> GRANTED
        granted.add(Manifest.permission.RECORD_AUDIO)
        assertTrue(manager.isGranted(MaximPermission.Microphone))
        assertEquals(PermissionStatus.GRANTED, manager.getStatus(MaximPermission.Microphone, activity))
        assertFalse(manager.shouldShowRationale(MaximPermission.Microphone, activity))
    }

    @Test
    fun `location is granted when either fine or coarse permission is authorized`() {
        val granted = mutableSetOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        val manager = createManager(grantedRuntimePerms = granted)

        assertTrue(manager.isGranted(MaximPermission.Location))
    }

    @Test
    fun `special permissions report granted status and settings intent safely`() {
        val specialGranted = mutableSetOf<MaximPermission>()
        val managerApi29 = createManager(
            sdkInt = Build.VERSION_CODES.Q,
            grantedSpecialPerms = specialGranted,
        )
        assertNull(managerApi29.getSettingsIntent(MaximPermission.ExactAlarm))

        val managerApi33 = createManager(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            grantedSpecialPerms = specialGranted,
        )
        val exactAlarmIntent: Intent? = managerApi33.getSettingsIntent(MaximPermission.ExactAlarm)
        assertNotNull(exactAlarmIntent)

        assertFalse(managerApi33.isGranted(MaximPermission.Accessibility))
        specialGranted.add(MaximPermission.Accessibility)
        assertTrue(managerApi33.isGranted(MaximPermission.Accessibility))
    }

    private fun createManager(
        sdkInt: Int = Build.VERSION_CODES.TIRAMISU,
        grantedRuntimePerms: Set<String> = emptySet(),
        grantedSpecialPerms: Set<MaximPermission> = emptySet(),
        rationalePerms: Set<String> = emptySet(),
    ): PermissionManager {
        val context = mockk<Context>(relaxed = true)
        every { context.packageName } returns "com.maxim.jarvis"
        every { context.applicationContext } returns context

        val prefs = createInMemorySharedPreferences()

        return PermissionManager(
            context = context,
            preferences = prefs,
            sdkVersionProvider = { sdkInt },
            runtimeGrantChecker = { perm -> perm in grantedRuntimePerms },
            specialPermissionChecker = { perm -> perm in grantedSpecialPerms },
            rationaleChecker = { _, perm -> perm in rationalePerms },
        )
    }

    private fun createInMemorySharedPreferences(): SharedPreferences {
        val map = linkedMapOf<String, Any?>()
        val prefs = mockk<SharedPreferences>(relaxed = true)
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)

        every { prefs.getBoolean(any(), any()) } answers { map[firstArg()] as? Boolean ?: secondArg() }
        every { prefs.edit() } returns editor
        every { editor.putBoolean(any(), any()) } answers {
            map[firstArg()] = secondArg<Boolean>()
            editor
        }
        every { editor.apply() } returns Unit
        return prefs
    }
}
