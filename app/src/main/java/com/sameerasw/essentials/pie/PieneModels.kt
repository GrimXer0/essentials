/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Pie Control
 * File: PieneModels.kt
 * Description: Direct port of Piene's slice, ring, module, slider, and look models + Gson config store.
 */

package com.sameerasw.essentials.pie

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.edit
import com.google.gson.Gson
import com.sameerasw.essentials.data.repository.SettingsRepository
import java.util.UUID

enum class SliceKind {
    ACTION,
    MODULE,
    RING,
    APP,
    SHORTCUT,
}

enum class ActionCategory(val label: String) {
    NAVIGATION("Navigation"),
    DEVICE("Device"),
    MEDIA("Media"),
    TEXT("Text"),
    OPEN("Open"),
    DEVELOPER("Developer"),
}

enum class BuiltInAction(
    val title: String,
    val description: String,
    val category: ActionCategory,
    val needsShell: Boolean = false,
    val suggested: Boolean = false,
) {
    // Navigation (standard Accessibility / Android APIs)
    BACK("Back", "Goes back one screen", ActionCategory.NAVIGATION, suggested = true),
    HOME("Home", "Goes to your home screen", ActionCategory.NAVIGATION),
    RECENTS("Recents", "Opens recent apps overview", ActionCategory.NAVIGATION),
    PREVIOUS_APP("Previous app", "Jumps to the last app you used", ActionCategory.NAVIGATION),
    NOTIFICATIONS("Notifications", "Opens the notification shade", ActionCategory.NAVIGATION),
    QUICK_SETTINGS("Quick Settings", "Opens the quick settings panel", ActionCategory.NAVIGATION),
    CLEAR_NOTIFICATIONS("Clear notifications", "Collapses / clears notification shade", ActionCategory.NAVIGATION, needsShell = true),
    WIFI_PANEL("Wi-Fi & internet", "Wi-Fi and mobile data in one place", ActionCategory.NAVIGATION),
    NFC_PANEL("NFC panel", "Turn NFC on or off", ActionCategory.NAVIGATION),
    VOLUME_PANEL("Volume panel", "Every volume slider at once", ActionCategory.NAVIGATION),
    ALL_APPS("All apps", "Opens your app drawer", ActionCategory.NAVIGATION),
    CLOSE_PANEL("Close panel", "Closes notifications and Quick Settings", ActionCategory.NAVIGATION),

    // Navigation (Privileged shell / Shizuku / Root)
    FORWARD("Forward", "Goes forward a page in your browser", ActionCategory.NAVIGATION, needsShell = true),
    MENU_KEY("Menu key", "Opens the menu of the app you're in", ActionCategory.NAVIGATION, needsShell = true),
    SEARCH_KEY("Search key", "Presses the search key", ActionCategory.NAVIGATION, needsShell = true),
    CLOSE_APP("Close app", "Closes the app you're in", ActionCategory.NAVIGATION, needsShell = true),
    CLEAR_RECENT_APPS("Clear recent apps", "Closes apps in Recents", ActionCategory.NAVIGATION, needsShell = true),

    // Device
    SCREENSHOT("Screenshot", "Captures what's on screen", ActionCategory.DEVICE, suggested = true),
    LOCK_SCREEN("Lock screen", "Turns the screen off", ActionCategory.DEVICE, suggested = true),
    POWER_MENU("Power menu", "Restart, power off and more", ActionCategory.DEVICE),
    SPLIT_SCREEN("Split screen", "Shows two apps side by side", ActionCategory.DEVICE),
    FLASHLIGHT("Flashlight", "Toggles the camera torch", ActionCategory.DEVICE),
    ROTATE_TOGGLE("Auto-rotate", "Turns auto-rotate on or off", ActionCategory.DEVICE, needsShell = true),
    ROTATE_LEFT("Rotate left", "Turns the screen to the left", ActionCategory.DEVICE, needsShell = true),
    ADAPTIVE_BRIGHTNESS("Adaptive brightness", "Turns adaptive brightness on or off", ActionCategory.DEVICE),
    SCREEN_TIMEOUT("Screen timeout", "Changes how long the screen stays on", ActionCategory.DEVICE),
    DND("Do Not Disturb", "Silences calls and alerts", ActionCategory.DEVICE, suggested = true),
    SOUND_MODE("Sound mode", "Switch between ring, vibrate and silent", ActionCategory.DEVICE),
    VOLUME_UP("Volume up", "Turns the volume up", ActionCategory.DEVICE),
    VOLUME_DOWN("Volume down", "Turns the volume down", ActionCategory.DEVICE),
    MEDIA_MUTE("Mute", "Mutes media sound", ActionCategory.DEVICE),
    SHOW_VOLUME_SLIDER("Show volume slider", "Shows the volume slider", ActionCategory.DEVICE),
    NIGHT_LIGHT("Night Light", "Tints the screen warm for night", ActionCategory.DEVICE, needsShell = true),
    EXTRA_DIM("Extra dim", "Dims below the lowest brightness", ActionCategory.DEVICE, needsShell = true),
    COLOR_INVERSION("Color inversion", "Swaps light and dark colors", ActionCategory.DEVICE, needsShell = true),
    GRAYSCALE("Grayscale", "Shows everything in black and white", ActionCategory.DEVICE, needsShell = true),
    ANSWER_OR_HANG_UP("Answer or hang up", "Answers a ringing call or ends the one you're on", ActionCategory.DEVICE),
    ACCESSIBILITY_SHORTCUT("Accessibility shortcut", "Runs your accessibility shortcut", ActionCategory.DEVICE),
    ACCESSIBILITY_BUTTON("Accessibility button", "Does what your accessibility button does", ActionCategory.DEVICE),
    WIFI_TOGGLE("Wi-Fi", "Turns Wi-Fi on or off", ActionCategory.DEVICE, needsShell = true),
    BLUETOOTH_TOGGLE("Bluetooth", "Turns Bluetooth on or off", ActionCategory.DEVICE, needsShell = true),
    MOBILE_DATA_TOGGLE("Mobile data", "Turns mobile data on or off", ActionCategory.DEVICE, needsShell = true),
    DARK_THEME_TOGGLE("Dark theme", "Switches between light and dark", ActionCategory.DEVICE, needsShell = true),
    BATTERY_SAVER_TOGGLE("Battery Saver", "Turns Battery Saver on or off", ActionCategory.DEVICE, needsShell = true),
    LOCATION_TOGGLE("Location", "Turns location on or off", ActionCategory.DEVICE, needsShell = true),
    FORCE_STOP("Force stop", "Stops the app you're in", ActionCategory.DEVICE, needsShell = true),
    RESTART("Restart", "Restarts your phone", ActionCategory.DEVICE, needsShell = true),
    RESTART_RECOVERY("Restart to recovery", "Restarts into recovery mode", ActionCategory.DEVICE, needsShell = true),
    RESTART_BOOTLOADER("Restart to bootloader", "Restarts into the bootloader", ActionCategory.DEVICE, needsShell = true),
    KEY_ENTER("Enter key", "Sends a hardware Enter key press", ActionCategory.DEVICE, needsShell = true),

    // Media
    MEDIA_PLAY_PAUSE("Play or pause", "Plays or pauses music and videos", ActionCategory.MEDIA, suggested = true),
    MEDIA_PREVIOUS("Previous track", "Skips to the previous song", ActionCategory.MEDIA),
    MEDIA_NEXT("Next track", "Skips to the next song", ActionCategory.MEDIA),
    MEDIA_OUTPUT("Media output", "Chooses where media plays", ActionCategory.MEDIA),

    // Text
    PAGE_UP("Page up", "Scrolls up one screen", ActionCategory.TEXT, needsShell = true),
    PAGE_DOWN("Page down", "Scrolls down one screen", ActionCategory.TEXT, needsShell = true),
    SCROLL_TO_TOP("Scroll to top", "Jumps to the top of the page", ActionCategory.TEXT, needsShell = true),
    SCROLL_TO_BOTTOM("Scroll to bottom", "Jumps to the end of the page", ActionCategory.TEXT, needsShell = true),
    SWITCH_KEYBOARD("Switch keyboard", "Changes to your next keyboard", ActionCategory.TEXT),

    // Open
    OPEN_WIFI_SETTINGS("Wi-Fi settings", "Opens Wi-Fi settings", ActionCategory.OPEN),
    OPEN_BLUETOOTH_SETTINGS("Bluetooth settings", "Opens Bluetooth settings", ActionCategory.OPEN),
    OPEN_BATTERY_SETTINGS("Battery settings", "Opens battery settings", ActionCategory.OPEN),
    OPEN_DATA_USAGE("Data usage", "Shows how much data you've used", ActionCategory.OPEN),
    OPEN_ASSISTANT("Assistant", "Opens your assistant", ActionCategory.OPEN),
    OPEN_WEB_SEARCH("Web search", "Searches the web", ActionCategory.OPEN),
    OPEN_APP_INFO("App info", "Opens info for the app you're in", ActionCategory.OPEN),
    OPEN_TIMER("Timer", "Opens your timer", ActionCategory.OPEN),
    OPEN_ALARMS("Alarms", "Opens your alarms", ActionCategory.OPEN),
    OPEN_HOTSPOT_SETTINGS("Hotspot settings", "Opens hotspot settings", ActionCategory.OPEN),
    OPEN_DISPLAY_SETTINGS("Display settings", "Opens display settings", ActionCategory.OPEN),
    OPEN_SOUND_SETTINGS("Sound settings", "Opens sound settings", ActionCategory.OPEN),
    OPEN_LOCATION_SETTINGS("Location settings", "Opens location settings", ActionCategory.OPEN),
    OPEN_MODES_SETTINGS("Modes settings", "Opens Modes and Do Not Disturb settings", ActionCategory.OPEN),
    OPEN_DEVELOPER_OPTIONS("Developer options", "Opens developer options", ActionCategory.OPEN),

    // Developer (Privileged shell / Shizuku / Root)
    DEV_LAYOUT_BOUNDS("Layout bounds", "Outlines every view on screen", ActionCategory.DEVELOPER, needsShell = true),
    DEV_PROFILE_RENDERING("Profile rendering", "Bars for how long each frame takes", ActionCategory.DEVELOPER, needsShell = true),
    DEV_GPU_OVERDRAW("GPU overdraw", "Colors what is drawn more than once", ActionCategory.DEVELOPER, needsShell = true),
    DEV_VIEW_UPDATES("View updates", "Flashes what redraws", ActionCategory.DEVELOPER, needsShell = true),
    DEV_LAYER_UPDATES("Layer updates", "Flashes hardware layers as they update", ActionCategory.DEVELOPER, needsShell = true),
    DEV_SHOW_REFRESH_RATE("Show refresh rate", "Shows the screen's refresh rate", ActionCategory.DEVELOPER, needsShell = true),
    DEV_DEMO_MODE("Demo mode", "A clean status bar for screenshots", ActionCategory.DEVELOPER, needsShell = true),
    DEV_SHOW_TAPS("Show taps", "Shows where you touch", ActionCategory.DEVELOPER, needsShell = true),
    DEV_POINTER_LOCATION("Pointer location", "Shows where you touch and its path", ActionCategory.DEVELOPER, needsShell = true),
    DEV_ANIMATION_SPEED("Animation speed", "Cycles animations through normal, half and off", ActionCategory.DEVELOPER, needsShell = true),
    DEV_WIRELESS_DEBUGGING("Wireless debugging", "Turns wireless debugging on or off", ActionCategory.DEVELOPER, needsShell = true),
    DEV_STAY_AWAKE("Stay awake while charging", "Keeps the screen on while it charges", ActionCategory.DEVELOPER, needsShell = true),
}

enum class ModuleType(
    val title: String,
    val description: String,
) {
    NOW_PLAYING("Now playing", "What's playing, its controls and a seek bar"),
    CALENDAR("Calendar", "What's left of your day, and a new event"),
    RECENT_APPS("Recent apps", "The apps you used last, to switch back in a swipe"),
    CURRENT_APP("Current app", "Force stop, App info and more for the app you're in"),
    MODES("Modes", "Switch Android Modes & Do Not Disturb"),
}

data class HoldSliceAction(
    val kind: SliceKind,
    val label: String,
    val subtitle: String = "",
    val action: BuiltInAction? = null,
    val appPackage: String? = null,
    val shortcutId: String? = null,
    val shortcutIntentUri: String? = null,
) {
    fun toExecutableSlice(): PieSliceItem =
        PieSliceItem(
            id = "hold_$label",
            kind = kind,
            label = label,
            subtitle = subtitle,
            action = action,
            appPackage = appPackage,
            shortcutId = shortcutId,
            shortcutIntentUri = shortcutIntentUri,
        )
}

data class PieSliceItem(
    val id: String = UUID.randomUUID().toString(),
    val kind: SliceKind,
    val label: String,
    val subtitle: String = "",
    val action: BuiltInAction? = null,
    val module: ModuleType? = null,
    val ringId: String? = null,
    val appPackage: String? = null,
    val shortcutId: String? = null,
    val shortcutIntentUri: String? = null,
    val hold: HoldSliceAction? = null,
)

data class CustomRing(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val iconKey: String = "apps",
    val items: List<PieSliceItem> = emptyList(),
)

enum class SliderKind(val label: String) {
    OFF("Off"),
    BRIGHTNESS("Brightness"),
    MEDIA_VOLUME("Media volume"),
    RING_VOLUME("Ring volume"),
    ALARM_VOLUME("Alarm volume"),
    FLASHLIGHT("Flashlight"),
    MEDIA_SEEK("Media seek"),
}

enum class PieThemeId(val label: String) {
    EXPRESSIVE("Expressive"),
    SOLID("Solid"),
}

enum class PieColorStyle(val label: String) {
    TONAL("App theme colors · Tonal"),
    VIBRANT("App theme colors · Vibrant"),
    MONOCHROME("Monochrome"),
}

enum class PieMotionStyle(val label: String, val subtitle: String) {
    FAN("Fan", "Opens as one"),
    RIPPLE("Ripple", "Middle first"),
    CASCADE("Cascade", "Slice by slice"),
    FLIP("Flip", "Turns face up"),
    GATHER("Gather", "Settles in"),
    SWEEP("Sweep", "Sweeps round"),
    SCALE("Scale", "Scales out"),
    FADE("Fade", "Fades in"),
}

enum class PieCenterMode(val label: String) {
    EMPTY("Off"),
    CLOCK("Clock"),
    DATE_BATTERY("Battery"),
    DATE("Date"),
}

enum class PieSoundMode(val label: String) {
    OFF("Off"),
    TILE("Tile"),
    PEBBLE("Pebble"),
    GLASS("Glass"),
    KEYS("Keys"),
    NOIR("Noir"),
    WOOD("Wood"),
    CLAY("Clay"),
    MATERIAL("Material"),
    CLICK("Click"),
    SOFT("Soft"),
    BUBBLE("Bubble"),
}

data class ThemeCustomization(
    val colorStyle: PieColorStyle = PieColorStyle.TONAL,
    val holePercent: Int = 42,
    val sliceGapDp: Int = 4,
    val cornerRadiusDp: Int = 17,
    val sliderBandThicknessDp: Int = 40,
    val shadowPercent: Int = 20,
    val shadowSoftnessPercent: Int = 50,
    val bevelEnabled: Boolean = false,
    val dimPercent: Int = 0,
    val iconSizeDp: Int = 26,
    val motionSpeedPercent: Int = 100,
    val motionStyle: PieMotionStyle = PieMotionStyle.FAN,
)

data class LookConfig(
    val activeTheme: PieThemeId = PieThemeId.EXPRESSIVE,
    val expressive: ThemeCustomization = ThemeCustomization(),
    val solid: ThemeCustomization = ThemeCustomization(sliceGapDp = 0, cornerRadiusDp = 18),
    val pieSizeDp: Int = 170,
    val fillTheEdge: Boolean = true,
    val centerMode: PieCenterMode = PieCenterMode.CLOCK,
    val soundMode: PieSoundMode = PieSoundMode.OFF,
) {
    fun currentCustomization(): ThemeCustomization =
        when (activeTheme) {
            PieThemeId.EXPRESSIVE -> expressive
            PieThemeId.SOLID -> solid
        }

    fun withCurrentCustomization(updated: ThemeCustomization): LookConfig =
        when (activeTheme) {
            PieThemeId.EXPRESSIVE -> copy(expressive = updated)
            PieThemeId.SOLID -> copy(solid = updated)
        }

    fun resetActiveTheme(): LookConfig {
        val defaults = LookConfig()
        return when (activeTheme) {
            PieThemeId.EXPRESSIVE -> copy(expressive = defaults.expressive)
            PieThemeId.SOLID -> copy(solid = defaults.solid)
        }
    }
}

enum class HapticStrength(val label: String) {
    LIGHT("Light"),
    MEDIUM("Medium"),
    STRONG("Strong"),
}

enum class HandleShape(val label: String) {
    PILL("Pill"),
    THREAD("Thread"),
    GLOW("Glow"),
    BEADS("Beads"),
    DROP("Drop"),
    MOON("Moon"),
    TAB("Tab"),
    AURORA("Aurora"),
}

enum class HandleColorMode(val label: String) {
    THEME("Theme"),
    ACCENT("Accent"),
    CONTRAST("Contrast"),
    CUSTOM("Custom"),
}

data class HandleConfig(
    val leftEdgeEnabled: Boolean = true,
    val rightEdgeEnabled: Boolean = true,
    val lengthDp: Int = 90,
    val thicknessDp: Int = 6,
    val heightPercent: Int = 40,
    val sameOnBothSides: Boolean = true,
    val rightLengthDp: Int = 90,
    val rightThicknessDp: Int = 6,
    val rightHeightPercent: Int = 40,
    val shape: HandleShape = HandleShape.PILL,
    val colorMode: HandleColorMode = HandleColorMode.THEME,
    val customColorArgb: Long = 0xFFF4B8A0L,
    val visibilityPercent: Int = 35,
    val stayAboveKeyboard: Boolean = true,
)

data class SettingsConfig(
    val pauseForGames: Boolean = true,
    val pauseForVideo: Boolean = true,
    val pauseInLandscape: Boolean = false,
    val pauseOnLockScreen: Boolean = true,
    val excludedPackages: List<String> = emptyList(),
    val hapticFeedback: Boolean = true,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
    val flickToSelect: Boolean = true,
    val centerTooltip: Boolean = false,
    val holdDelayMs: Int = 0,
)

enum class NowPlayingSeekStyle(val label: String) {
    WAVY("Wavy"),
    STRAIGHT("Straight"),
    OFF("Off"),
}

enum class NowPlayingCoverMode(val label: String) {
    IN_CENTER("In the center"),
    OFF("Off"),
}

enum class NowPlayingSliceMode(val label: String) {
    COVER("The cover"),
    ICON("Icon"),
}

data class NowPlayingModuleConfig(
    val seekStyle: NowPlayingSeekStyle = NowPlayingSeekStyle.WAVY,
    val coverMode: NowPlayingCoverMode = NowPlayingCoverMode.IN_CENTER,
    val sliceMode: NowPlayingSliceMode = NowPlayingSliceMode.COVER,
)

data class PieneConfig(
    val slices: List<PieSliceItem> = defaultSlices(),
    val rings: List<CustomRing> = defaultRings(),
    val outerRingEnabled: Boolean = false,
    val outerRingId: String? = null,
    val topSlider: SliderKind = SliderKind.BRIGHTNESS,
    val middleSlider: SliderKind = SliderKind.OFF,
    val bottomSlider: SliderKind = SliderKind.MEDIA_VOLUME,
    val sliderTapToSet: Boolean = true,
    val nowPlaying: NowPlayingModuleConfig = NowPlayingModuleConfig(),
    val hiddenModeIds: Set<String> = emptySet(),
    val look: LookConfig = LookConfig(),
    val handle: HandleConfig = HandleConfig(),
    val settings: SettingsConfig = SettingsConfig(),
) {
    /** Sanitize nullable fields that Gson could deserialize as null on older configs. */
    fun sanitized(): PieneConfig =
        copy(
            slices = (slices ?: defaultSlices()).takeIf { it.isNotEmpty() } ?: defaultSlices(),
            rings = (rings ?: defaultRings()).takeIf { it.isNotEmpty() } ?: defaultRings(),
            topSlider = topSlider ?: SliderKind.BRIGHTNESS,
            middleSlider = middleSlider ?: SliderKind.OFF,
            bottomSlider = bottomSlider ?: SliderKind.MEDIA_VOLUME,
            nowPlaying = nowPlaying ?: NowPlayingModuleConfig(),
            hiddenModeIds = hiddenModeIds ?: emptySet(),
            look = look ?: LookConfig(),
            handle = handle ?: HandleConfig(),
            settings = settings ?: SettingsConfig(),
        )

    companion object {
        const val MAX_SLICES = 7
        const val MAX_RING_ITEMS = 8

        fun defaultRings(): List<CustomRing> =
            listOf(
                CustomRing(
                    id = "ring_apps",
                    name = "Apps",
                    iconKey = "apps",
                    items =
                        listOf(
                            PieSliceItem("ring_apps_all", SliceKind.ACTION, "All apps", "Navigation", action = BuiltInAction.ALL_APPS),
                            PieSliceItem("ring_apps_prev", SliceKind.ACTION, "Previous app", "Navigation", action = BuiltInAction.PREVIOUS_APP),
                            PieSliceItem("ring_apps_split", SliceKind.ACTION, "Split screen", "Device", action = BuiltInAction.SPLIT_SCREEN),
                            PieSliceItem("ring_apps_shot", SliceKind.ACTION, "Screenshot", "Device", action = BuiltInAction.SCREENSHOT),
                            PieSliceItem("ring_apps_lock", SliceKind.ACTION, "Lock screen", "Device", action = BuiltInAction.LOCK_SCREEN),
                        ),
                ),
                CustomRing(
                    id = "ring_navigation",
                    name = "Navigation",
                    iconKey = "navigation",
                    items =
                        listOf(
                            PieSliceItem("ring_nav_back", SliceKind.ACTION, "Back", "Navigation", action = BuiltInAction.BACK),
                            PieSliceItem("ring_nav_forward", SliceKind.ACTION, "Forward", "Privileged", action = BuiltInAction.FORWARD),
                            PieSliceItem("ring_nav_menu", SliceKind.ACTION, "Menu key", "Privileged", action = BuiltInAction.MENU_KEY),
                            PieSliceItem("ring_nav_search", SliceKind.ACTION, "Search key", "Privileged", action = BuiltInAction.SEARCH_KEY),
                        ),
                ),
                CustomRing(
                    id = "ring_media",
                    name = "Media",
                    iconKey = "media",
                    items =
                        listOf(
                            PieSliceItem("ring_media_prev", SliceKind.ACTION, "Previous track", "Media", action = BuiltInAction.MEDIA_PREVIOUS),
                            PieSliceItem("ring_media_play", SliceKind.ACTION, "Play or pause", "Media", action = BuiltInAction.MEDIA_PLAY_PAUSE),
                            PieSliceItem("ring_media_next", SliceKind.ACTION, "Next track", "Media", action = BuiltInAction.MEDIA_NEXT),
                        ),
                ),
            )

        fun defaultSlices(): List<PieSliceItem> =
            listOf(
                PieSliceItem("slice_qs", SliceKind.ACTION, "Quick Settings", "Navigation", action = BuiltInAction.QUICK_SETTINGS),
                PieSliceItem("slice_notif", SliceKind.ACTION, "Notifications", "Navigation", action = BuiltInAction.NOTIFICATIONS),
                PieSliceItem("slice_home", SliceKind.ACTION, "Home", "Navigation", action = BuiltInAction.HOME),
                PieSliceItem("slice_recents", SliceKind.ACTION, "Recents", "Navigation", action = BuiltInAction.RECENTS),
                PieSliceItem("slice_apps_ring", SliceKind.RING, "Apps", "Ring · 5 buttons", ringId = "ring_apps"),
            )
    }
}

object PieConfigStore {
    private val gson = Gson()

    fun load(context: Context): PieneConfig {
        val prefs = context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(SettingsRepository.KEY_PIE_CONTROL_SLICES, null)
        if (raw.isNullOrBlank() || !raw.trimStart().startsWith("{")) {
            return seedAppsRingIfPlaceholder(context, PieneConfig())
        }
        val cfg = runCatching {
            gson.fromJson(raw, PieneConfig::class.java)?.sanitized() ?: PieneConfig()
        }.getOrDefault(PieneConfig())
        return seedAppsRingIfPlaceholder(context, cfg)
    }

    /**
     * Like Piene: if the Apps ring still holds the placeholder app-function actions,
     * replace it with the five most commonly installed apps resolved from the device.
     */
    private fun seedAppsRingIfPlaceholder(context: Context, cfg: PieneConfig): PieneConfig {
        val appsRing = cfg.rings.firstOrNull { it.id == "ring_apps" }
        val isPlaceholder =
            appsRing != null && appsRing.items.isNotEmpty() && appsRing.items.all { it.kind == SliceKind.ACTION }
        if (!isPlaceholder) return cfg

        val discovered = discoverTopFiveApps(context)
        if (discovered.isEmpty()) return cfg

        val next =
            cfg.copy(
                rings =
                    cfg.rings.map { ring ->
                        if (ring.id == "ring_apps") ring.copy(items = discovered) else ring
                    },
                slices =
                    cfg.slices.map { slice ->
                        if (slice.ringId == "ring_apps") {
                            slice.copy(subtitle = "Ring · ${discovered.size} buttons")
                        } else {
                            slice
                        }
                    },
            )
        save(context, next)
        return next
    }

    private fun discoverTopFiveApps(context: Context): List<PieSliceItem> {
        val pm = context.packageManager
        val foundPkgs = LinkedHashSet<String>()

        fun tryIntent(intent: Intent) {
            val resolved =
                runCatching {
                    pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                }.getOrNull()?.activityInfo?.packageName
            if (
                !resolved.isNullOrBlank() &&
                resolved != "android" &&
                resolved != context.packageName &&
                pm.getLaunchIntentForPackage(resolved) != null
            ) {
                foundPkgs.add(resolved)
            }
        }

        // 1. Phone / Dialer
        tryIntent(Intent(Intent.ACTION_DIAL))
        // 2. Messages
        tryIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING))
        // 3. Camera
        tryIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
        // 4. Browser
        tryIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
        // 5. Maps
        tryIntent(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=coffee")))

        // Fill up to 5 with other common categories if any didn't resolve
        val fallbackIntents =
            listOf(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MAPS),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR),
            )
        for (fallback in fallbackIntents) {
            if (foundPkgs.size >= 5) break
            tryIntent(fallback)
        }

        // Last resort: any launchable third-party app
        if (foundPkgs.size < 5) {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val all =
                runCatching { pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL) }
                    .getOrDefault(emptyList())
            for (ri in all) {
                if (foundPkgs.size >= 5) break
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg != context.packageName) foundPkgs.add(pkg)
            }
        }

        return foundPkgs.take(5).map { pkg ->
            val label =
                runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                }.getOrDefault(pkg)
            PieSliceItem(
                id = "ring_apps_$pkg",
                kind = SliceKind.APP,
                label = label,
                subtitle = "App",
                appPackage = pkg,
            )
        }
    }

    fun save(context: Context, config: PieneConfig) {
        val prefs = context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putString(SettingsRepository.KEY_PIE_CONTROL_SLICES, gson.toJson(config.sanitized()))
        }
    }
}
