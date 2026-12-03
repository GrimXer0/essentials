/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Pie Control
 * File: PieActionExecutor.kt
 * Description: Direct port of Piene's ActionExecutor wired to Essentials' AccessibilityService, FlashlightHandler, DeviceLockUtils, and ShellUtils.
 */

package com.sameerasw.essentials.pie

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.sameerasw.essentials.domain.ScreenOffMethod
import com.sameerasw.essentials.services.PieControlAccessibilityService
import com.sameerasw.essentials.services.tiles.ScreenOffAccessibilityService
import com.sameerasw.essentials.utils.DeviceLockUtils
import com.sameerasw.essentials.utils.ShellUtils
import kotlin.math.pow
import kotlin.math.roundToInt

object PieActionExecutor {

    @Volatile
    var isFlashlightOn: Boolean = false
        private set

    private fun runShell(context: Context, featureLabel: String, command: String) {
        if (!ShellUtils.hasPermission(context)) {
            toast(context, "$featureLabel requires Shizuku or root in Essentials")
            return
        }
        ShellUtils.runCommand(context, command, featureName = featureLabel)
    }

    fun executeSlice(context: Context, slice: PieSliceItem) {
        when (slice.kind) {
            SliceKind.ACTION -> {
                val action = slice.action ?: return
                executeAction(context, action)
            }
            SliceKind.APP -> {
                val pkg = slice.appPackage ?: return
                launchApp(context, pkg)
            }
            SliceKind.SHORTCUT -> {
                launchShortcut(
                    context = context,
                    packageName = slice.appPackage,
                    shortcutId = slice.shortcutId,
                    intentUri = slice.shortcutIntentUri,
                )
            }
            SliceKind.RING, SliceKind.MODULE -> {
                // Handled directly in the interactive pie overlay UI
            }
        }
    }

    fun executeAction(context: Context, action: BuiltInAction) {
        val acc = PieControlAccessibilityService.instance
        when (action) {
            BuiltInAction.BACK -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            }
            BuiltInAction.HOME -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            }
            BuiltInAction.RECENTS -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            }
            BuiltInAction.PREVIOUS_APP -> {
                val prev = PieControlAccessibilityService.previousForegroundPackage
                if (!prev.isNullOrBlank() && prev != context.packageName) {
                    launchApp(context, prev)
                } else {
                    requireAccessibility(context, acc) {
                        it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                    }
                }
            }
            BuiltInAction.NOTIFICATIONS -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            }
            BuiltInAction.QUICK_SETTINGS -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            }
            BuiltInAction.CLOSE_PANEL -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && acc != null) {
                    acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                } else {
                    acc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                }
            }
            BuiltInAction.CLEAR_NOTIFICATIONS -> {
                runShell(context, "Clear notifications", "cmd statusbar collapse")
            }
            BuiltInAction.WIFI_PANEL -> openPanel(context, Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_WIFI_SETTINGS)
            BuiltInAction.NFC_PANEL -> openPanel(context, Settings.Panel.ACTION_NFC, Settings.ACTION_NFC_SETTINGS)
            BuiltInAction.VOLUME_PANEL -> openPanel(context, Settings.Panel.ACTION_VOLUME, Settings.ACTION_SOUND_SETTINGS)
            BuiltInAction.ALL_APPS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && acc != null) {
                    acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_ALL_APPS)
                } else {
                    val home =
                        Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    runCatching { context.startActivity(home) }
                }
            }

            // Privileged navigation / key actions via Essentials' ShellUtils
            BuiltInAction.FORWARD -> runShell(context, "Forward", "input keyevent ${KeyEvent.KEYCODE_FORWARD}")
            BuiltInAction.MENU_KEY -> runShell(context, "Menu key", "input keyevent ${KeyEvent.KEYCODE_MENU}")
            BuiltInAction.SEARCH_KEY -> runShell(context, "Search key", "input keyevent ${KeyEvent.KEYCODE_SEARCH}")
            BuiltInAction.KEY_ENTER -> runShell(context, "Enter key", "input keyevent ${KeyEvent.KEYCODE_ENTER}")
            BuiltInAction.CLOSE_APP -> {
                val target = PieControlAccessibilityService.currentForegroundPackage
                if (target.isNullOrBlank() || target == context.packageName) {
                    toast(context, "No foreground app to close")
                } else {
                    runShell(context, "Close app", "am force-stop $target")
                }
            }
            BuiltInAction.CLEAR_RECENT_APPS -> {
                runShell(context, "Clear recent apps", "am kill-all")
            }
            BuiltInAction.ROTATE_TOGGLE -> {
                runShell(
                    context,
                    "Auto-rotate",
                    "cur=\$(settings get system accelerometer_rotation); if [ \"\$cur\" = \"1\" ]; then settings put system accelerometer_rotation 0; else settings put system accelerometer_rotation 1; fi",
                )
            }

            // Device actions
            BuiltInAction.SCREENSHOT -> requireAccessibility(context, acc) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                }
            }
            BuiltInAction.LOCK_SCREEN -> {
                if (ScreenOffAccessibilityService.instance != null) {
                    DeviceLockUtils.lockDevice(context, ScreenOffMethod.ACCESSIBILITY)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && acc != null) {
                    acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                } else {
                    DeviceLockUtils.lockDevice(context, ScreenOffMethod.ACCESSIBILITY)
                }
            }
            BuiltInAction.POWER_MENU -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
            }
            BuiltInAction.SPLIT_SCREEN -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
            }
            BuiltInAction.FLASHLIGHT -> toggleFlashlight(context)
            BuiltInAction.ROTATE_LEFT -> {
                runShell(
                    context,
                    "Rotate left",
                    "settings put system accelerometer_rotation 0; cur=\$(settings get system user_rotation); next=\$(( (cur + 1) % 4 )); settings put system user_rotation \$next",
                )
            }
            BuiltInAction.ADAPTIVE_BRIGHTNESS -> toggleAdaptiveBrightness(context)
            BuiltInAction.SCREEN_TIMEOUT -> cycleScreenTimeout(context)
            BuiltInAction.DND -> toggleDnd(context)
            BuiltInAction.SOUND_MODE -> cycleSoundMode(context)
            BuiltInAction.VOLUME_UP -> adjustVolume(context, AudioManager.ADJUST_RAISE)
            BuiltInAction.VOLUME_DOWN -> adjustVolume(context, AudioManager.ADJUST_LOWER)
            BuiltInAction.MEDIA_MUTE -> toggleMediaMute(context)
            BuiltInAction.SHOW_VOLUME_SLIDER -> adjustVolume(context, AudioManager.ADJUST_SAME)
            BuiltInAction.NIGHT_LIGHT -> toggleSecureSetting(context, "Night Light", "night_display_activated")
            BuiltInAction.EXTRA_DIM -> toggleSecureSetting(context, "Extra dim", "reduce_bright_colors_activated")
            BuiltInAction.COLOR_INVERSION -> toggleSecureSetting(context, "Color inversion", "accessibility_display_inversion_enabled")
            BuiltInAction.GRAYSCALE -> {
                runShell(
                    context,
                    "Grayscale",
                    "cur=\$(settings get secure accessibility_display_daltonizer_enabled); if [ \"\$cur\" = \"1\" ]; then settings put secure accessibility_display_daltonizer_enabled 0; else settings put secure accessibility_display_daltonizer 0; settings put secure accessibility_display_daltonizer_enabled 1; fi",
                )
            }
            BuiltInAction.ANSWER_OR_HANG_UP -> dispatchMediaKey(context, KeyEvent.KEYCODE_HEADSETHOOK)
            BuiltInAction.ACCESSIBILITY_SHORTCUT -> requireAccessibility(context, acc) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_SHORTCUT)
                }
            }
            BuiltInAction.ACCESSIBILITY_BUTTON -> requireAccessibility(context, acc) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_BUTTON)
                }
            }
            BuiltInAction.WIFI_TOGGLE -> {
                runShell(context, "Wi-Fi", "cur=\$(settings get global wifi_on); if [ \"\$cur\" = \"1\" ]; then svc wifi disable; else svc wifi enable; fi")
            }
            BuiltInAction.BLUETOOTH_TOGGLE -> {
                runShell(context, "Bluetooth", "cur=\$(settings get global bluetooth_on); if [ \"\$cur\" = \"1\" ]; then svc bluetooth disable; else svc bluetooth enable; fi")
            }
            BuiltInAction.MOBILE_DATA_TOGGLE -> {
                runShell(context, "Mobile data", "cur=\$(settings get global mobile_data); if [ \"\$cur\" = \"1\" ]; then svc data disable; else svc data enable; fi")
            }
            BuiltInAction.DARK_THEME_TOGGLE -> {
                runShell(context, "Dark theme", "cur=\$(cmd uimode night); case \"\$cur\" in *yes*) cmd uimode night no ;; *) cmd uimode night yes ;; esac")
            }
            BuiltInAction.BATTERY_SAVER_TOGGLE -> {
                runShell(context, "Battery Saver", "cur=\$(settings get global low_power); if [ \"\$cur\" = \"1\" ]; then settings put global low_power 0; else settings put global low_power 1; fi")
            }
            BuiltInAction.LOCATION_TOGGLE -> {
                runShell(context, "Location", "cur=\$(settings get secure location_mode); if [ \"\$cur\" = \"0\" ]; then settings put secure location_mode 3; else settings put secure location_mode 0; fi")
            }
            BuiltInAction.FORCE_STOP -> {
                val target = PieControlAccessibilityService.currentForegroundPackage
                if (target.isNullOrBlank() || target == context.packageName) {
                    toast(context, "No foreground app to force stop")
                } else {
                    runShell(context, "Force stop", "am force-stop $target")
                }
            }
            BuiltInAction.RESTART -> runShell(context, "Restart", "svc power reboot")
            BuiltInAction.RESTART_RECOVERY -> runShell(context, "Restart to recovery", "svc power reboot recovery")
            BuiltInAction.RESTART_BOOTLOADER -> runShell(context, "Restart to bootloader", "svc power reboot bootloader")

            // Media actions
            BuiltInAction.MEDIA_PLAY_PAUSE -> dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            BuiltInAction.MEDIA_NEXT -> dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
            BuiltInAction.MEDIA_PREVIOUS -> dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            BuiltInAction.MEDIA_OUTPUT -> openPanel(context, "com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG", Settings.ACTION_SOUND_SETTINGS)

            // Text actions
            BuiltInAction.PAGE_UP -> runShell(context, "Page up", "input keyevent ${KeyEvent.KEYCODE_PAGE_UP}")
            BuiltInAction.PAGE_DOWN -> runShell(context, "Page down", "input keyevent ${KeyEvent.KEYCODE_PAGE_DOWN}")
            BuiltInAction.SCROLL_TO_TOP -> runShell(context, "Scroll to top", "input keyevent ${KeyEvent.KEYCODE_MOVE_HOME}")
            BuiltInAction.SCROLL_TO_BOTTOM -> runShell(context, "Scroll to bottom", "input keyevent ${KeyEvent.KEYCODE_MOVE_END}")
            BuiltInAction.SWITCH_KEYBOARD -> {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
            }

            // Open actions
            BuiltInAction.OPEN_WIFI_SETTINGS -> startActionIntent(context, Settings.ACTION_WIFI_SETTINGS)
            BuiltInAction.OPEN_BLUETOOTH_SETTINGS -> startActionIntent(context, Settings.ACTION_BLUETOOTH_SETTINGS)
            BuiltInAction.OPEN_BATTERY_SETTINGS -> startActionIntent(context, Intent.ACTION_POWER_USAGE_SUMMARY)
            BuiltInAction.OPEN_DATA_USAGE -> startActionIntent(context, Settings.ACTION_DATA_USAGE_SETTINGS)
            BuiltInAction.OPEN_ASSISTANT -> openPanel(context, Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST)
            BuiltInAction.OPEN_WEB_SEARCH -> startActionIntent(context, Intent.ACTION_WEB_SEARCH)
            BuiltInAction.OPEN_APP_INFO -> {
                val pkg = PieControlAccessibilityService.currentForegroundPackage ?: context.packageName
                openAppInfo(context, pkg)
            }
            BuiltInAction.OPEN_TIMER -> startActionIntent(context, AlarmClock.ACTION_SHOW_TIMERS)
            BuiltInAction.OPEN_ALARMS -> startActionIntent(context, AlarmClock.ACTION_SHOW_ALARMS)
            BuiltInAction.OPEN_HOTSPOT_SETTINGS -> openPanel(context, "android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS)
            BuiltInAction.OPEN_DISPLAY_SETTINGS -> startActionIntent(context, Settings.ACTION_DISPLAY_SETTINGS)
            BuiltInAction.OPEN_SOUND_SETTINGS -> startActionIntent(context, Settings.ACTION_SOUND_SETTINGS)
            BuiltInAction.OPEN_LOCATION_SETTINGS -> startActionIntent(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            BuiltInAction.OPEN_MODES_SETTINGS -> openPanel(context, "android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            BuiltInAction.OPEN_DEVELOPER_OPTIONS -> startActionIntent(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

            // Developer actions via ShellUtils
            BuiltInAction.DEV_LAYOUT_BOUNDS -> toggleSysProp(context, "Layout bounds", "debug.layout", "true", "false")
            BuiltInAction.DEV_PROFILE_RENDERING -> toggleSysProp(context, "Profile rendering", "debug.hwui.profile", "visual_bars", "false")
            BuiltInAction.DEV_GPU_OVERDRAW -> toggleSysProp(context, "GPU overdraw", "debug.hwui.overdraw", "show", "false")
            BuiltInAction.DEV_VIEW_UPDATES -> toggleSysProp(context, "View updates", "debug.hwui.show_dirty_regions", "true", "false")
            BuiltInAction.DEV_LAYER_UPDATES -> toggleSysProp(context, "Layer updates", "debug.hwui.show_layers_updates", "true", "false")
            BuiltInAction.DEV_SHOW_REFRESH_RATE -> {
                runShell(
                    context,
                    "Show refresh rate",
                    "cur=\$(settings get system show_refresh_rate); if [ \"\$cur\" = \"1\" ]; then settings put system show_refresh_rate 0; service call SurfaceFlinger 1034 i32 0; else settings put system show_refresh_rate 1; service call SurfaceFlinger 1034 i32 1; fi",
                )
            }
            BuiltInAction.DEV_DEMO_MODE -> {
                runShell(
                    context,
                    "Demo mode",
                    "cur=\$(settings get global sysui_tuner_demo_on); if [ \"\$cur\" = \"1\" ]; then settings put global sysui_tuner_demo_on 0; am broadcast -a com.android.systemui.demo -e command exit; else settings put global sysui_demo_allowed 1; settings put global sysui_tuner_demo_on 1; am broadcast -a com.android.systemui.demo -e command enter; am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200; am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false; am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4; fi",
                )
            }
            BuiltInAction.DEV_SHOW_TAPS -> toggleSystemSetting(context, "Show taps", "show_touches")
            BuiltInAction.DEV_POINTER_LOCATION -> toggleSystemSetting(context, "Pointer location", "pointer_location")
            BuiltInAction.DEV_ANIMATION_SPEED -> {
                runShell(
                    context,
                    "Animation speed",
                    "cur=\$(settings get global animator_duration_scale); case \"\$cur\" in 1|1.0) next=0.5 ;; 0.5) next=0.0 ;; *) next=1.0 ;; esac; settings put global window_animation_scale \$next; settings put global transition_animation_scale \$next; settings put global animator_duration_scale \$next",
                )
            }
            BuiltInAction.DEV_WIRELESS_DEBUGGING -> toggleGlobalSetting(context, "Wireless debugging", "adb_wifi_enabled")
            BuiltInAction.DEV_STAY_AWAKE -> {
                runShell(
                    context,
                    "Stay awake while charging",
                    "cur=\$(settings get global stay_on_while_plugged_in); if [ \"\$cur\" = \"0\" ] || [ \"\$cur\" = \"null\" ]; then settings put global stay_on_while_plugged_in 7; else settings put global stay_on_while_plugged_in 0; fi",
                )
            }
        }
    }

    fun launchApp(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
                .onFailure { toast(context, "Couldn't open $packageName") }
        } else {
            toast(context, "App not found")
        }
    }

    fun openAppInfo(context: Context, packageName: String) {
        val intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        runCatching { context.startActivity(intent) }
    }

    fun launchShortcut(
        context: Context,
        packageName: String?,
        shortcutId: String?,
        intentUri: String?,
    ) {
        if (!packageName.isNullOrBlank() && !shortcutId.isNullOrBlank()) {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            if (launcherApps != null && launcherApps.hasShortcutHostPermission()) {
                val ok =
                    runCatching {
                        launcherApps.startShortcut(packageName, shortcutId, null, null, Process.myUserHandle())
                        true
                    }.getOrDefault(false)
                if (ok) return
            }
        }

        if (!intentUri.isNullOrBlank()) {
            val parsed =
                runCatching {
                    Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }.getOrNull()
            if (parsed != null) {
                val started =
                    runCatching {
                        context.startActivity(parsed)
                        true
                    }.getOrDefault(false)
                if (started) return

                val comp = parsed.component?.flattenToShortString()
                if (comp != null && ShellUtils.hasPermission(context)) {
                    ShellUtils.runCommand(context, "am start -n $comp", featureName = "Shortcut")
                    return
                }
            }
        }

        if (!packageName.isNullOrBlank()) {
            launchApp(context, packageName)
        }
    }

    fun readSliderFraction(context: Context, kind: SliderKind): Float =
        when (kind) {
            SliderKind.OFF -> 0f
            SliderKind.BRIGHTNESS -> {
                val cur = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) }.getOrDefault(128)
                val linear = (cur / 255f).coerceIn(0f, 1f)
                linear.toDouble().pow(1.0 / 1.5).toFloat().coerceIn(0f, 1f)
            }
            SliderKind.MEDIA_VOLUME -> readStreamFraction(context, AudioManager.STREAM_MUSIC)
            SliderKind.RING_VOLUME -> readStreamFraction(context, AudioManager.STREAM_RING)
            SliderKind.ALARM_VOLUME -> readStreamFraction(context, AudioManager.STREAM_ALARM)
            SliderKind.FLASHLIGHT -> readFlashlightFraction(context)
            SliderKind.MEDIA_SEEK -> PieModuleDataProvider.getNowPlayingSnapshot(context).progressFraction
        }

    fun writeSliderFraction(context: Context, kind: SliderKind, fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        when (kind) {
            SliderKind.OFF -> Unit
            SliderKind.BRIGHTNESS -> {
                val linear = clamped.toDouble().pow(1.5).toFloat()
                val value = (linear * 255f).roundToInt().coerceIn(0, 255)
                if (Settings.System.canWrite(context)) {
                    runCatching {
                        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
                    }
                } else if (ShellUtils.hasPermission(context)) {
                    ShellUtils.runCommand(context, "settings put system screen_brightness_mode 0; settings put system screen_brightness $value", notifyOnError = false)
                }
            }
            SliderKind.MEDIA_VOLUME -> writeStreamFraction(context, AudioManager.STREAM_MUSIC, clamped)
            SliderKind.RING_VOLUME -> writeStreamFraction(context, AudioManager.STREAM_RING, clamped)
            SliderKind.ALARM_VOLUME -> writeStreamFraction(context, AudioManager.STREAM_ALARM, clamped)
            SliderKind.FLASHLIGHT -> writeFlashlightFraction(context, clamped)
            SliderKind.MEDIA_SEEK -> PieModuleDataProvider.seekActiveMedia(context, clamped)
        }
    }

    private fun readStreamFraction(context: Context, stream: Int): Float {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0.5f
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val cur = am.getStreamVolume(stream)
        return (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    private fun writeStreamFraction(context: Context, stream: Int, fraction: Float) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val target = (fraction * max).roundToInt().coerceIn(0, max)
        runCatching { am.setStreamVolume(stream, target, 0) }
    }

    private fun toggleFlashlight(context: Context) {
        val mainAcc = ScreenOffAccessibilityService.instance
        if (mainAcc != null) {
            mainAcc.flashlightHandler.toggleFlashlight()
            isFlashlightOn = mainAcc.flashlightHandler.isTorchOn
            return
        }
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        runCatching {
            val id = findFlashCameraId(cm) ?: return
            val next = !isFlashlightOn
            cm.setTorchMode(id, next)
            isFlashlightOn = next
        }
    }

    private fun findFlashCameraId(cm: CameraManager): String? =
        cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }

    private fun readFlashlightFraction(context: Context): Float {
        val isOn = ScreenOffAccessibilityService.instance?.flashlightHandler?.isTorchOn ?: isFlashlightOn
        if (!isOn) return 0f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return 1f
            return runCatching {
                val id = findFlashCameraId(cm) ?: return 1f
                val max = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                if (max <= 1) return 1f
                (cm.getTorchStrengthLevel(id).toFloat() / max.toFloat()).coerceIn(0f, 1f)
            }.getOrDefault(1f)
        }
        return 1f
    }

    private fun writeFlashlightFraction(context: Context, fraction: Float) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        runCatching {
            val id = findFlashCameraId(cm) ?: return
            if (fraction <= 0.03f) {
                cm.setTorchMode(id, false)
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val max = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                if (max > 1) {
                    val level = (fraction * max).roundToInt().coerceIn(1, max)
                    cm.turnOnTorchWithStrengthLevel(id, level)
                    return
                }
            }
            cm.setTorchMode(id, true)
        }
    }

    private fun toggleDnd(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!nm.isNotificationPolicyAccessGranted) {
            startActionIntent(context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            return
        }
        val next =
            if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                NotificationManager.INTERRUPTION_FILTER_PRIORITY
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
        runCatching { nm.setInterruptionFilter(next) }
    }

    private fun dispatchMediaKey(context: Context, keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun toggleMediaMute(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (cur > 0) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
    }

    private fun openPanel(context: Context, panelAction: String, fallbackAction: String) {
        val panelIntent = Intent(panelAction).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val ok = runCatching { context.startActivity(panelIntent); true }.getOrDefault(false)
        if (!ok) {
            startActionIntent(context, fallbackAction)
        }
    }

    private fun startActionIntent(context: Context, action: String) {
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
    }

    private fun toggleAdaptiveBrightness(context: Context) {
        val cur = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) }.getOrDefault(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val next = if (cur == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        if (Settings.System.canWrite(context)) {
            runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, next) }
        } else {
            runShell(context, "Adaptive brightness", "settings put system screen_brightness_mode $next")
        }
    }

    private fun cycleScreenTimeout(context: Context) {
        val steps = listOf(30_000, 60_000, 120_000, 300_000, 600_000)
        val cur = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000) }.getOrDefault(60_000)
        val next = steps.firstOrNull { it > cur } ?: steps.first()
        val label = if (next < 60_000) "${next / 1000}s" else "${next / 60_000}m"
        if (Settings.System.canWrite(context)) {
            runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, next)
                toast(context, "Screen timeout: $label")
            }
        } else {
            runShell(context, "Screen timeout", "settings put system screen_off_timeout $next")
        }
    }

    private fun cycleSoundMode(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val next =
            when (am.ringerMode) {
                AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                else -> AudioManager.RINGER_MODE_NORMAL
            }
        runCatching { am.ringerMode = next }
    }

    private fun adjustVolume(context: Context, direction: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI) }
    }

    private fun toggleSecureSetting(context: Context, label: String, key: String) {
        runShell(context, label, "cur=\$(settings get secure $key); if [ \"\$cur\" = \"1\" ]; then settings put secure $key 0; else settings put secure $key 1; fi")
    }

    private fun toggleSystemSetting(context: Context, label: String, key: String) {
        runShell(context, label, "cur=\$(settings get system $key); if [ \"\$cur\" = \"1\" ]; then settings put system $key 0; else settings put system $key 1; fi")
    }

    private fun toggleGlobalSetting(context: Context, label: String, key: String) {
        runShell(context, label, "cur=\$(settings get global $key); if [ \"\$cur\" = \"1\" ]; then settings put global $key 0; else settings put global $key 1; fi")
    }

    private fun toggleSysProp(context: Context, label: String, prop: String, onVal: String, offVal: String) {
        runShell(context, label, "cur=\$(getprop $prop); if [ \"\$cur\" = \"$onVal\" ]; then setprop $prop $offVal; else setprop $prop $onVal; fi; service call activity 1599295570")
    }

    private inline fun requireAccessibility(
        context: Context,
        acc: PieControlAccessibilityService?,
        block: (PieControlAccessibilityService) -> Unit,
    ) {
        if (acc != null) {
            block(acc)
        } else {
            toast(context, "Enable Essentials Accessibility Service")
        }
    }

    private fun toast(context: Context, msg: String) {
        Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show()
    }
}
