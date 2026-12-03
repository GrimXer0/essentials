/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Pie Control
 * File: PieModuleDataProvider.kt
 * Description: Direct port of Piene's ModuleDataProvider wired to Essentials' NotificationListener, ZenModeController, ShellUtils, and AccessibilityService.
 */

package com.sameerasw.essentials.pie

import android.Manifest
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.Settings
import android.service.notification.Condition
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.hamondev.shevery.api.SheveryBinderWrapper
import com.hamondev.shevery.api.SheveryPrivilege
import com.sameerasw.essentials.domain.controller.ZenModeController
import com.sameerasw.essentials.services.NotificationListener
import com.sameerasw.essentials.services.PieControlAccessibilityService
import com.sameerasw.essentials.utils.ShellUtils
import com.sameerasw.essentials.utils.ShizukuUtils
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object PieModuleDataProvider {

    enum class RadialGlyph {
        PREV, PLAY, PAUSE, NEXT, HEART, CUSTOM_ICON,
        CALENDAR, PLUS, DIRECTIONS, LINK, SHARE, OPEN,
        APP_ICON, FORCE_STOP, APP_INFO, SPLIT_SCREEN, NOTIFICATIONS, MEDIA_OUTPUT,
        MODE_ON, MODE_OFF, MODE_BEDTIME, MODE_DRIVING, MODES_SETTINGS,
    }

    data class RadialModuleNode(
        val id: String,
        val label: String,
        val glyph: RadialGlyph,
        val appPackage: String? = null,
        val customDrawable: Drawable? = null,
        val isHighlightedDefault: Boolean = false,
        val subNodes: List<RadialModuleNode> = emptyList(),
        val onExecute: (Context) -> Unit,
    )

    data class NowPlayingSnapshot(
        val hasSession: Boolean,
        val isPlaying: Boolean,
        val title: String,
        val artist: String,
        val artwork: Bitmap?,
        val positionMs: Long,
        val durationMs: Long,
        val controls: List<RadialModuleNode>,
        val playbackSpeed: Float = 1f,
        val capturedElapsedRealtimeMs: Long = SystemClock.elapsedRealtime(),
    ) {
        val progressFraction: Float
            get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

        fun livePositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
            val maxDur = durationMs.coerceAtLeast(positionMs)
            if (!isPlaying) return positionMs.coerceIn(0L, maxDur)
            val elapsed = (nowElapsedMs - capturedElapsedRealtimeMs).coerceAtLeast(0L)
            val speed = if (playbackSpeed > 0f) playbackSpeed else 1f
            return (positionMs + (elapsed * speed).toLong()).coerceIn(0L, maxDur)
        }

        fun liveProgressFraction(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Float {
            if (durationMs <= 0L) return 0f
            return (livePositionMs(nowElapsedMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
    }

    fun getActiveMediaController(context: Context): MediaController? {
        val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
        val listener = ComponentName(context, NotificationListener::class.java)
        val sessions = runCatching { msm.getActiveSessions(listener) }.getOrNull() ?: return null
        return sessions.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: sessions.firstOrNull()
    }

    fun getNowPlayingSnapshot(context: Context): NowPlayingSnapshot {
        val controller = getActiveMediaController(context)
        if (controller == null) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val playing = am?.isMusicActive == true
            val fallbackControls =
                listOf(
                    RadialModuleNode("np_next", "Next", RadialGlyph.NEXT) {
                        PieActionExecutor.executeAction(it, BuiltInAction.MEDIA_NEXT)
                    },
                    RadialModuleNode(
                        "np_play",
                        if (playing) "Pause" else "Play",
                        if (playing) RadialGlyph.PAUSE else RadialGlyph.PLAY,
                        isHighlightedDefault = true,
                    ) {
                        PieActionExecutor.executeAction(it, BuiltInAction.MEDIA_PLAY_PAUSE)
                    },
                    RadialModuleNode("np_prev", "Previous", RadialGlyph.PREV) {
                        PieActionExecutor.executeAction(it, BuiltInAction.MEDIA_PREVIOUS)
                    },
                )
            return NowPlayingSnapshot(
                hasSession = false,
                isPlaying = playing,
                title = if (playing) "Now playing" else "Nothing playing",
                artist = "",
                artwork = null,
                positionMs = 0L,
                durationMs = 0L,
                controls = fallbackControls,
            )
        }

        val state = controller.playbackState
        val meta = controller.metadata
        val isPlaying = state?.state == PlaybackState.STATE_PLAYING
        val title =
            meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: "Now playing"
        val artist =
            meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: ""
        val artwork =
            meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val durationMs = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        val rawPos = state?.position ?: 0L
        val computedPos =
            if (isPlaying && state != null && state.lastPositionUpdateTime > 0L) {
                val elapsed = (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
                (rawPos + (elapsed * state.playbackSpeed).toLong()).coerceIn(0L, durationMs.coerceAtLeast(rawPos))
            } else {
                rawPos.coerceAtLeast(0L)
            }

        val coreControls =
            listOf(
                RadialModuleNode("np_next", "Next", RadialGlyph.NEXT) {
                    runCatching { controller.transportControls.skipToNext() }
                        .onFailure { PieActionExecutor.executeAction(context, BuiltInAction.MEDIA_NEXT) }
                },
                RadialModuleNode(
                    id = "np_play_pause",
                    label = if (isPlaying) "Pause" else "Play",
                    glyph = if (isPlaying) RadialGlyph.PAUSE else RadialGlyph.PLAY,
                    isHighlightedDefault = true,
                ) {
                    runCatching {
                        if (isPlaying) controller.transportControls.pause() else controller.transportControls.play()
                    }.onFailure { PieActionExecutor.executeAction(context, BuiltInAction.MEDIA_PLAY_PAUSE) }
                },
                RadialModuleNode("np_prev", "Previous", RadialGlyph.PREV) {
                    runCatching { controller.transportControls.skipToPrevious() }
                        .onFailure { PieActionExecutor.executeAction(context, BuiltInAction.MEDIA_PREVIOUS) }
                },
            )

        val customActions = state?.customActions.orEmpty().take(2)
        val pkgCtx = runCatching { context.createPackageContext(controller.packageName, 0) }.getOrNull()
        val customNodes =
            customActions.mapIndexed { idx, ca ->
                val drawable =
                    runCatching {
                        if (ca.icon != 0 && pkgCtx != null) ContextCompat.getDrawable(pkgCtx, ca.icon) else null
                    }.getOrNull()
                val name = ca.name?.toString().orEmpty().ifBlank { "Action" }
                val actionKey = ca.action
                val extras: Bundle? = ca.extras
                val glyph = if (drawable != null) RadialGlyph.CUSTOM_ICON else RadialGlyph.HEART
                RadialModuleNode(
                    id = "np_custom_$idx",
                    label = name,
                    glyph = glyph,
                    customDrawable = drawable,
                ) {
                    runCatching { controller.transportControls.sendCustomAction(actionKey, extras) }
                }
            }

        val half = customNodes.size / 2
        val controls = customNodes.take(half) + coreControls + customNodes.drop(half)

        return NowPlayingSnapshot(
            hasSession = true,
            isPlaying = isPlaying,
            title = title,
            artist = artist,
            artwork = artwork,
            positionMs = computedPos,
            durationMs = durationMs,
            controls = controls,
            playbackSpeed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            capturedElapsedRealtimeMs = SystemClock.elapsedRealtime(),
        )
    }

    fun seekActiveMedia(context: Context, fraction: Float) {
        val controller = getActiveMediaController(context) ?: return
        val dur = controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        if (dur > 0L) {
            val targetMs = (dur * fraction.coerceIn(0f, 1f)).toLong().coerceIn(0L, dur)
            runCatching { controller.transportControls.seekTo(targetMs) }
        }
    }

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.getDefault(), "%d:%02d", mins, secs)
    }

    fun getCalendarNodes(context: Context): List<RadialModuleNode> {
        val nodes = mutableListOf<RadialModuleNode>()
        nodes.add(
            RadialModuleNode("cal_new", "New event", RadialGlyph.PLUS) { ctx ->
                val intent =
                    Intent(Intent.ACTION_INSERT).apply {
                        data = CalendarContract.Events.CONTENT_URI
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                runCatching { ctx.startActivity(intent) }
            },
        )

        val hasPerm =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            nodes.add(
                RadialModuleNode("cal_perm", "Open Calendar", RadialGlyph.CALENDAR) { ctx ->
                    val intent =
                        Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    runCatching { ctx.startActivity(intent) }
                },
            )
            return nodes
        }

        val now = System.currentTimeMillis()
        val endOfDay =
            Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
            }.timeInMillis

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, now - 30 * 60_000L)
        ContentUris.appendId(builder, endOfDay)

        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val projection =
            arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.DESCRIPTION,
            )

        val selection =
            "${CalendarContract.Events.DELETED} = 0 " +
                "AND ${CalendarContract.Calendars.VISIBLE} = 1 " +
                "AND (${CalendarContract.Events.STATUS} IS NULL OR ${CalendarContract.Events.STATUS} != ${CalendarContract.Events.STATUS_CANCELED}) " +
                "AND (${CalendarContract.Events.SELF_ATTENDEE_STATUS} IS NULL OR ${CalendarContract.Events.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED})"

        runCatching {
            context.contentResolver.query(
                builder.build(),
                projection,
                selection,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                var count = 0
                while (c.moveToNext() && count < 5) {
                    val eventId = c.getLong(0)
                    val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Untitled event"
                    val begin = c.getLong(2)
                    val end = c.getLong(3)
                    val location = c.getString(4)?.trim().orEmpty()
                    val desc = c.getString(5)?.trim().orEmpty()
                    val range = "${timeFmt.format(Date(begin))}–${timeFmt.format(Date(end))}"
                    val url = extractFirstUrl(location) ?: extractFirstUrl(desc)

                    val subNodes = mutableListOf<RadialModuleNode>()
                    if (location.isNotBlank()) {
                        subNodes.add(
                            RadialModuleNode("cal_dir_$eventId", "Directions", RadialGlyph.DIRECTIONS) { ctx ->
                                val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(location)}")
                                val mapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                runCatching { ctx.startActivity(mapIntent) }
                            },
                        )
                    }
                    if (!url.isNullOrBlank()) {
                        subNodes.add(
                            RadialModuleNode("cal_link_$eventId", "Join link", RadialGlyph.LINK) { ctx ->
                                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                runCatching { ctx.startActivity(webIntent) }
                            },
                        )
                    }
                    if (subNodes.isNotEmpty()) {
                        subNodes.add(
                            RadialModuleNode("cal_share_$eventId", "Share", RadialGlyph.SHARE) { ctx ->
                                val share =
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "$title · $range${if (location.isNotBlank()) "\n$location" else ""}")
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                runCatching { ctx.startActivity(Intent.createChooser(share, "Share event").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            },
                        )
                    }

                    nodes.add(
                        RadialModuleNode(
                            id = "cal_ev_$eventId",
                            label = "$title · $range",
                            glyph = RadialGlyph.CALENDAR,
                            subNodes = subNodes,
                        ) { ctx ->
                            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        },
                    )
                    count++
                }
            }
        }

        if (nodes.size == 1) {
            nodes.add(
                RadialModuleNode("cal_none", "No more events today", RadialGlyph.CALENDAR) { ctx ->
                    val intent =
                        Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    runCatching { ctx.startActivity(intent) }
                },
            )
        }
        return nodes
    }

    private fun extractFirstUrl(text: String): String? {
        if (text.isBlank()) return null
        val regex = Regex("https?://\\S+")
        return regex.find(text)?.value?.trimEnd(')', '.', ',', '>')
    }

    fun getRecentAppNodes(context: Context): List<RadialModuleNode> {
        val pm = context.packageManager
        val pkgs = LinkedHashSet<String>()
        PieControlAccessibilityService.getRecentPackages().forEach { pkgs.add(it) }
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        if (usm != null) {
            val end = System.currentTimeMillis()
            val stats =
                runCatching {
                    usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 24 * 3600_000L, end)
                }.getOrNull().orEmpty()
            stats.sortedByDescending { it.lastTimeUsed }.forEach { st ->
                if (st.lastTimeUsed > 0L) pkgs.add(st.packageName)
            }
        }

        val currentFg = PieControlAccessibilityService.currentForegroundPackage
        val valid =
            pkgs.filter { pkg ->
                pkg != context.packageName &&
                    pkg != currentFg &&
                    pkg != "com.android.systemui" &&
                    pm.getLaunchIntentForPackage(pkg) != null
            }.take(5)

        return valid.map { pkg ->
            val label = PieAppAndShortcutRepository.loadAppLabel(context, pkg)
            RadialModuleNode(
                id = "recent_$pkg",
                label = label,
                glyph = RadialGlyph.APP_ICON,
                appPackage = pkg,
            ) { ctx ->
                PieActionExecutor.launchApp(ctx, pkg)
            }
        }
    }

    fun getCurrentAppNodes(context: Context): List<RadialModuleNode> {
        val pkg = PieControlAccessibilityService.currentForegroundPackage ?: context.packageName
        return listOf(
            RadialModuleNode("cur_force_stop", "Force stop", RadialGlyph.FORCE_STOP) { ctx ->
                PieActionExecutor.executeAction(ctx, BuiltInAction.FORCE_STOP)
            },
            RadialModuleNode("cur_info", "App info", RadialGlyph.APP_INFO) { ctx ->
                PieActionExecutor.openAppInfo(ctx, pkg)
            },
            RadialModuleNode("cur_split", "Split screen", RadialGlyph.SPLIT_SCREEN) { ctx ->
                PieActionExecutor.executeAction(ctx, BuiltInAction.SPLIT_SCREEN)
            },
            RadialModuleNode("cur_notif", "Notifications", RadialGlyph.NOTIFICATIONS) { ctx ->
                val intent =
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                runCatching { ctx.startActivity(intent) }
                    .onFailure { Toast.makeText(ctx, "Unable to open notifications", Toast.LENGTH_SHORT).show() }
            },
        )
    }

    private const val MODES_SERVICE = "contextual_mode"
    private const val MODES_MANAGER = "android.app.modes.IContextualModeManager"
    private const val NOTIF_MANAGER = "android.app.INotificationManager"
    private const val IMPLICIT_RULE_PREFIX = "implicit_"

    @Volatile
    private var hiddenApiBypassed = false

    private fun ensureHiddenApiBypass() {
        if (!hiddenApiBypassed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            hiddenApiBypassed = true
            runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
        }
    }

    private fun hasShizukuOrShevery(): Pair<Boolean, Boolean> {
        val shizukuOk = runCatching { ShizukuUtils.isShizukuAvailable() && ShizukuUtils.hasPermission() }.getOrDefault(false)
        val sheveryOk = runCatching { SheveryPrivilege.pingBinder() && SheveryPrivilege.isGranted() }.getOrDefault(false)
        return shizukuOk to sheveryOk
    }

    private fun invokeModesService(name: String, types: Array<Class<*>>, vararg args: Any?): Any? {
        val (shizukuOk, sheveryOk) = hasShizukuOrShevery()
        if (!shizukuOk && !sheveryOk) return null
        ensureHiddenApiBypass()

        val candidates =
            listOf(
                MODES_SERVICE to MODES_MANAGER,
                "notification" to NOTIF_MANAGER,
            )
        for ((serviceName, managerName) in candidates) {
            val raw = runCatching { SystemServiceHelper.getSystemService(serviceName) }.getOrNull() ?: continue
            val wrappedBinder: IBinder = if (shizukuOk) ShizukuBinderWrapper(raw) else SheveryBinderWrapper(raw)
            val result =
                runCatching {
                    val manager =
                        Class.forName("$managerName\$Stub")
                            .getMethod("asInterface", IBinder::class.java)
                            .invoke(null, wrappedBinder) ?: return@runCatching null
                    val managerClass = Class.forName(managerName)
                    val method =
                        managerClass.methods.firstOrNull {
                            it.name == name && it.parameterTypes.contentEquals(types)
                        } ?: return@runCatching null
                    method.invoke(manager, *args)
                }
            if (result.isSuccess && result.getOrNull() != null) {
                return result.getOrNull()
            }
            if (result.isSuccess && name == "setAutomaticZenRuleState") {
                return Unit
            }
        }
        return null
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseZenRulesMap(result: Any?): Map<String, AutomaticZenRule> =
        when (result) {
            null -> emptyMap()
            is Map<*, *> ->
                result.entries.mapNotNull { (k, v) ->
                    val id = k as? String ?: return@mapNotNull null
                    val rule = v as? AutomaticZenRule ?: return@mapNotNull null
                    id to rule
                }.toMap()
            else ->
                runCatching {
                    ensureHiddenApiBypass()
                    val list = result.javaClass.getMethod("getList").invoke(result) as List<Any>
                    list.mapNotNull { item ->
                        val cls = item.javaClass
                        val id = cls.getDeclaredField("mId").apply { isAccessible = true }.get(item) as? String ?: return@mapNotNull null
                        val rule = cls.getDeclaredField("mRule").apply { isAccessible = true }.get(item) as? AutomaticZenRule ?: return@mapNotNull null
                        id to rule
                    }.toMap()
                }.getOrDefault(emptyMap())
        }

    private fun isManualDndActive(context: Context): Boolean {
        val config = invokeModesService("getZenModeConfig", emptyArray())
        if (config != null) {
            val manualRule = runCatching { config.javaClass.getField("manualRule").get(config) }.getOrNull() ?: return false
            runCatching { manualRule.javaClass.getMethod("isManualActive").invoke(manualRule) as? Boolean }.getOrNull()?.let { return it }
            val cond = runCatching { manualRule.javaClass.getField("condition").get(manualRule) as? Condition }.getOrNull()
            return cond?.state == Condition.STATE_TRUE
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return nm != null && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }

    /** Direct port of Piene's Modes module supporting BOTH Essentials' Shizuku/ZenModeController AND Shevery + HiddenApiBypass! */
    fun getModesNodes(context: Context, hiddenModeIds: Set<String> = emptySet()): List<RadialModuleNode> {
        ensureHiddenApiBypass()
        val nodes = mutableListOf<RadialModuleNode>()
        val (shizukuOk, sheveryOk) = hasShizukuOrShevery()

        if (!shizukuOk && !sheveryOk) {
            val shizukuPing = runCatching { ShizukuUtils.isShizukuAvailable() }.getOrDefault(false)
            val sheveryPing = runCatching { SheveryPrivilege.pingBinder() }.getOrDefault(false)
            nodes.add(
                RadialModuleNode(
                    id = "modes_connect",
                    label = if (shizukuPing || sheveryPing) "Grant Shizuku / Shevery" else "Connect Shizuku / Shevery",
                    glyph = RadialGlyph.MODES_SETTINGS,
                ) { ctx ->
                    when {
                        shizukuPing -> ShizukuUtils.requestPermission()
                        sheveryPing -> runCatching { SheveryPrivilege.requestPermission(1004) }
                        else -> Toast.makeText(ctx, "Start Shizuku or Shevery to list system Modes", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            val dndActive = isManualDndActive(context)
            nodes.add(
                RadialModuleNode(
                    id = "mode_dnd",
                    label = if (dndActive) "Do Not Disturb · On" else "Do Not Disturb",
                    glyph = if (dndActive) RadialGlyph.MODE_ON else RadialGlyph.MODE_OFF,
                    isHighlightedDefault = dndActive,
                ) { ctx ->
                    PieActionExecutor.executeAction(ctx, BuiltInAction.DND)
                },
            )
            nodes.add(
                RadialModuleNode("modes_settings", "Modes settings", RadialGlyph.MODES_SETTINGS) { ctx ->
                    PieActionExecutor.executeAction(ctx, BuiltInAction.OPEN_MODES_SETTINGS)
                },
            )
            return nodes
        }

        // 1. Manual Do Not Disturb
        if ("mode_dnd" !in hiddenModeIds) {
            val dndActive = isManualDndActive(context)
            nodes.add(
                RadialModuleNode(
                    id = "mode_dnd",
                    label = if (dndActive) "Do Not Disturb · On" else "Do Not Disturb",
                    glyph = if (dndActive) RadialGlyph.MODE_ON else RadialGlyph.MODE_OFF,
                    isHighlightedDefault = dndActive,
                ) { ctx ->
                    val target = if (dndActive) "off" else "priority"
                    if (ShellUtils.hasPermission(ctx)) {
                        ShellUtils.runCommand(ctx, "cmd notification set_dnd $target", notifyOnError = false)
                    } else {
                        PieActionExecutor.executeAction(ctx, BuiltInAction.DND)
                    }
                },
            )
        }

        // 2. All system & custom Android Modes (via ZenModeController when Shizuku is active, or direct Shevery/Shizuku binder)
        val rules =
            parseZenRulesMap(invokeModesService("getAutomaticZenRules", emptyArray()))
                .filterKeys { !it.startsWith(IMPLICIT_RULE_PREFIX) }

        val sorted =
            rules.entries.mapNotNull { (id, rule) ->
                if ("mode_$id" in hiddenModeIds) return@mapNotNull null
                val name = rule.name?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val lower = name.lowercase()
                if (lower.contains("flip to shhh") || lower.contains("game dashboard")) return@mapNotNull null
                val state = invokeModesService("getAutomaticZenRuleState", arrayOf(String::class.java), id) as? Int
                val isActive = rule.isEnabled && state == Condition.STATE_TRUE
                Triple(id, rule, Pair(name, isActive))
            }.sortedWith(
                compareByDescending<Triple<String, AutomaticZenRule, Pair<String, Boolean>>> { it.third.second }
                    .thenBy { it.third.first.lowercase() },
            )

        sorted.take(6).forEach { (ruleId, rule, info) ->
            val (name, isActive) = info
            val condId = rule.conditionId ?: Uri.parse("condition://android/manual/$ruleId")
            val modeDrawable = loadRuleIconDrawable(context, rule)
            val fallbackGlyph = resolveRuleFallbackGlyph(rule, name, isActive)
            nodes.add(
                RadialModuleNode(
                    id = "mode_$ruleId",
                    label = if (isActive) "$name · On" else name,
                    glyph = if (modeDrawable != null) RadialGlyph.CUSTOM_ICON else fallbackGlyph,
                    customDrawable = modeDrawable,
                    isHighlightedDefault = isActive,
                ) { _ ->
                    CoroutineScope(Dispatchers.IO).launch {
                        if (shizukuOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                            val res = runCatching { ZenModeController.setActive(ruleId, name, !isActive) }.getOrNull()
                            if (res == ZenModeController.Result.DONE) return@launch
                        }
                        val state = if (!isActive) Condition.STATE_TRUE else Condition.STATE_FALSE
                        val condition =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                Condition(condId, name, state, Condition.SOURCE_USER_ACTION)
                            } else {
                                Condition(condId, name, state)
                            }
                        invokeModesService(
                            "setAutomaticZenRuleState",
                            arrayOf(String::class.java, Condition::class.java),
                            ruleId,
                            condition,
                        )
                    }
                },
            )
        }

        // 3. Modes settings
        if ("modes_settings" !in hiddenModeIds) {
            nodes.add(
                RadialModuleNode("modes_settings", "Modes settings", RadialGlyph.MODES_SETTINGS) { ctx ->
                    PieActionExecutor.executeAction(ctx, BuiltInAction.OPEN_MODES_SETTINGS)
                },
            )
        }

        return nodes
    }

    private fun resolveRuleFallbackGlyph(rule: AutomaticZenRule, name: String, isActive: Boolean): RadialGlyph {
        val type =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                runCatching { rule.type }.getOrDefault(AutomaticZenRule.TYPE_UNKNOWN)
            } else {
                -1
            }
        val lower = name.lowercase()
        return when {
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && type == AutomaticZenRule.TYPE_BEDTIME) || lower.contains("bedtime") || lower.contains("sleep") -> RadialGlyph.MODE_BEDTIME
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && type == AutomaticZenRule.TYPE_DRIVING) || lower.contains("driving") || lower.contains("drive") -> RadialGlyph.MODE_DRIVING
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && type == AutomaticZenRule.TYPE_SCHEDULE_CALENDAR) -> RadialGlyph.CALENDAR
            isActive -> RadialGlyph.MODE_ON
            else -> RadialGlyph.MODE_OFF
        }
    }

    private fun loadRuleIconDrawable(context: Context, rule: AutomaticZenRule): Drawable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
        val iconResId = runCatching { rule.iconResId }.getOrDefault(0)
        if (iconResId == 0) return null
        val pkg =
            runCatching {
                AutomaticZenRule::class.java.getMethod("getPackageName").invoke(rule) as? String
            }.getOrNull()
                ?: rule.owner?.packageName
                ?: rule.configurationActivity?.packageName
                ?: "android"
        if (pkg != "android") {
            runCatching {
                context.packageManager.getResourcesForApplication(pkg).getDrawable(iconResId, null)
            }.getOrNull()?.let { return it }
        }
        return runCatching {
            android.content.res.Resources.getSystem().getDrawable(iconResId, null)
        }.getOrNull()
    }
}
