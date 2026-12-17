package app.olauncher.features.assistant.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import app.olauncher.features.assistant.domain.PhoneAction
import app.olauncher.features.assistant.domain.PhoneActions

/**
 * Carries out [PhoneAction]s with the phone's own apps, through ordinary intents: no extra permission, and
 * nothing that contacts anyone without the user pressing Call or Send in that app.
 */
object PhoneActionLauncher {

    /** Launchable apps, for "open …". */
    fun installedApps(context: Context): List<PhoneActions.InstalledApp> {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching { pm.queryIntentActivities(main, 0) }.getOrDefault(emptyList())
            .filter { it.activityInfo.packageName != context.packageName || it.activityInfo.name.endsWith("ChatActivity").not() }
            .map { PhoneActions.InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.packageName }
    }

    /** The intent for [action], or null when it doesn't start an activity (the flashlight). */
    fun intent(context: Context, action: PhoneAction): Intent? = when (action.kind) {
        PhoneAction.Kind.OPEN_APP -> context.packageManager.getLaunchIntentForPackage(action.arg("package"))
        PhoneAction.Kind.TIMER -> Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, action.arg("seconds").toIntOrNull() ?: 60)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .apply { action.arg("label").takeIf { it.isNotBlank() }?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) } }
        PhoneAction.Kind.ALARM -> Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, action.arg("hour").toIntOrNull() ?: 7)
            .putExtra(AlarmClock.EXTRA_MINUTES, action.arg("minutes").toIntOrNull() ?: 0)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .apply {
                action.arg("label").takeIf { it.isNotBlank() }?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                val days = action.arg("days").split(',').mapNotNull { it.trim().toIntOrNull() }
                if (days.isNotEmpty()) putExtra(AlarmClock.EXTRA_DAYS, ArrayList(days))
            }
        PhoneAction.Kind.NAVIGATE -> Intent(Intent.ACTION_VIEW, Uri.parse(PhoneActions.directionsUrl(action.arg("destination"), action.arg("mode"))))
        PhoneAction.Kind.SETTINGS -> settingsIntent(context, action.arg("page"))
        PhoneAction.Kind.FLASHLIGHT -> null
        PhoneAction.Kind.CALL -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", action.arg("number"), null))
        PhoneAction.Kind.TEXT -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(action.arg("number"))))
            .putExtra("sms_body", action.arg("message"))
        PhoneAction.Kind.EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(action.arg("to"), "@")))
            .apply {
                if (action.arg("to").isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(action.arg("to")))
                putExtra(Intent.EXTRA_SUBJECT, action.arg("subject"))
                putExtra(Intent.EXTRA_TEXT, action.arg("body"))
            }
    }

    /** Whether some app on the phone can carry out [action]. */
    fun canRun(context: Context, action: PhoneAction): Boolean {
        if (action.kind == PhoneAction.Kind.FLASHLIGHT) return hasFlash(context)
        val i = intent(context, action) ?: return false
        return i.resolveActivity(context.packageManager) != null
    }

    /** Starts [action] from [context] (an activity on screen); false when nothing could handle it. */
    fun run(context: Context, action: PhoneAction): Boolean {
        if (action.kind == PhoneAction.Kind.FLASHLIGHT) return setFlashlight(context, action.arg("on").toBoolean())
        val i = intent(context, action) ?: return false
        if (context !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(i); true
        } catch (_: ActivityNotFoundException) {
            // a settings page this phone doesn't have: the main Settings screen instead
            if (action.kind == PhoneAction.Kind.SETTINGS) runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }.isSuccess else false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun settingsIntent(context: Context, page: String): Intent {
        val q = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val action = when (page) {
            // Android 10+: a small panel over the current screen with the switch itself
            "wifi" -> if (q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "internet" -> if (q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
            "nfc" -> if (q) Settings.Panel.ACTION_NFC else Settings.ACTION_NFC_SETTINGS
            "volume" -> if (q) Settings.Panel.ACTION_VOLUME else Settings.ACTION_SOUND_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "mobile_data" -> Settings.ACTION_DATA_ROAMING_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "notifications" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Settings.ACTION_APP_NOTIFICATION_SETTINGS else Settings.ACTION_SETTINGS
            "do_not_disturb" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS else Settings.ACTION_SOUND_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "date_time" -> Settings.ACTION_DATE_SETTINGS
            "language" -> Settings.ACTION_LOCALE_SETTINGS
            "security" -> Settings.ACTION_SECURITY_SETTINGS
            "default_apps" -> Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS
            "this_app" -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return Intent(action).apply {
            if (page == "this_app") data = Uri.fromParts("package", context.packageName, null)
            // the system's notification list rather than one app's
            if (page == "notifications" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) setAction("android.settings.NOTIFICATION_SETTINGS")
        }
    }

    // ---- flashlight (no permission needed for the torch)

    fun hasFlash(context: Context) = torchCamera(context) != null

    private fun torchCamera(context: Context): String? = runCatching {
        val cm = context.getSystemService(CameraManager::class.java)
        cm.cameraIdList.firstOrNull { id -> cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    }.getOrNull()

    fun setFlashlight(context: Context, on: Boolean): Boolean = runCatching {
        val id = torchCamera(context) ?: return false
        context.getSystemService(CameraManager::class.java).setTorchMode(id, on)
        true
    }.getOrDefault(false)
}
