/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Pie Control
 * File: PieCanvasIcons.kt
 * Description: Direct port of Piene's PieCanvasIcons using Essentials' bundled Material Symbols Rounded drawables.
 */

package com.sameerasw.essentials.pie

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.sameerasw.essentials.R
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

object PieCanvasIcons {
    private val drawableCache = ConcurrentHashMap<Int, Drawable>()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    @DrawableRes
    fun actionIconRes(action: BuiltInAction): Int =
        when (action) {
            BuiltInAction.BACK -> R.drawable.rounded_arrow_back_24
            BuiltInAction.FORWARD -> R.drawable.rounded_arrow_forward_24
            BuiltInAction.HOME -> R.drawable.rounded_home_24
            BuiltInAction.RECENTS -> R.drawable.rounded_playing_cards_24
            BuiltInAction.PREVIOUS_APP -> R.drawable.rounded_history_24
            BuiltInAction.NOTIFICATIONS -> R.drawable.rounded_notifications_24
            BuiltInAction.QUICK_SETTINGS -> R.drawable.rounded_settings_24
            BuiltInAction.CLEAR_NOTIFICATIONS -> R.drawable.rounded_notifications_off_24
            BuiltInAction.WIFI_PANEL -> R.drawable.rounded_wifi_24
            BuiltInAction.NFC_PANEL -> R.drawable.rounded_nfc_24
            BuiltInAction.VOLUME_PANEL -> R.drawable.rounded_volume_up_24
            BuiltInAction.ALL_APPS -> R.drawable.rounded_apps_24
            BuiltInAction.CLOSE_PANEL -> R.drawable.rounded_close_24
            BuiltInAction.MENU_KEY -> R.drawable.rounded_apps_24
            BuiltInAction.SEARCH_KEY -> R.drawable.rounded_search_24
            BuiltInAction.CLOSE_APP -> R.drawable.rounded_close_24
            BuiltInAction.CLEAR_RECENT_APPS -> R.drawable.rounded_delete_24
            BuiltInAction.SCREENSHOT -> R.drawable.rounded_smartphone_24
            BuiltInAction.LOCK_SCREEN -> R.drawable.rounded_lock_24
            BuiltInAction.FLASHLIGHT -> R.drawable.rounded_flashlight_on_24
            BuiltInAction.DND -> R.drawable.rounded_do_not_disturb_on_24
            BuiltInAction.POWER_MENU -> R.drawable.rounded_power_settings_new_24
            BuiltInAction.SPLIT_SCREEN -> R.drawable.rounded_splitscreen_24
            BuiltInAction.ROTATE_TOGGLE -> R.drawable.rounded_refresh_24
            BuiltInAction.ROTATE_LEFT -> R.drawable.rounded_refresh_24
            BuiltInAction.ADAPTIVE_BRIGHTNESS -> R.drawable.rounded_brightness_auto_24
            BuiltInAction.SCREEN_TIMEOUT -> R.drawable.rounded_timer_24
            BuiltInAction.SOUND_MODE -> R.drawable.rounded_volume_up_24
            BuiltInAction.VOLUME_UP -> R.drawable.rounded_volume_up_24
            BuiltInAction.VOLUME_DOWN -> R.drawable.rounded_volume_down_24
            BuiltInAction.MEDIA_MUTE -> R.drawable.rounded_volume_off_24
            BuiltInAction.SHOW_VOLUME_SLIDER -> R.drawable.rounded_volume_up_24
            BuiltInAction.NIGHT_LIGHT -> R.drawable.rounded_bedtime_24
            BuiltInAction.EXTRA_DIM -> R.drawable.rounded_brightness_6_24
            BuiltInAction.COLOR_INVERSION -> R.drawable.rounded_palette_24
            BuiltInAction.GRAYSCALE -> R.drawable.rounded_palette_24
            BuiltInAction.ANSWER_OR_HANG_UP -> R.drawable.rounded_call_24
            BuiltInAction.ACCESSIBILITY_SHORTCUT -> R.drawable.rounded_accessibility_new_24
            BuiltInAction.ACCESSIBILITY_BUTTON -> R.drawable.rounded_accessibility_new_24
            BuiltInAction.WIFI_TOGGLE -> R.drawable.rounded_wifi_24
            BuiltInAction.BLUETOOTH_TOGGLE -> R.drawable.rounded_bluetooth_24
            BuiltInAction.MOBILE_DATA_TOGGLE -> R.drawable.rounded_wifi_24
            BuiltInAction.DARK_THEME_TOGGLE -> R.drawable.rounded_palette_24
            BuiltInAction.BATTERY_SAVER_TOGGLE -> R.drawable.rounded_power_settings_new_24
            BuiltInAction.LOCATION_TOGGLE -> R.drawable.rounded_location_on_24
            BuiltInAction.FORCE_STOP -> R.drawable.rounded_stop_circle_24
            BuiltInAction.RESTART -> R.drawable.rounded_refresh_24
            BuiltInAction.RESTART_RECOVERY -> R.drawable.rounded_refresh_24
            BuiltInAction.RESTART_BOOTLOADER -> R.drawable.rounded_power_settings_new_24
            BuiltInAction.KEY_ENTER -> R.drawable.rounded_keyboard_return_24
            BuiltInAction.MEDIA_PLAY_PAUSE -> R.drawable.rounded_play_arrow_24
            BuiltInAction.MEDIA_NEXT -> R.drawable.rounded_skip_next_24
            BuiltInAction.MEDIA_PREVIOUS -> R.drawable.rounded_skip_previous_24
            BuiltInAction.MEDIA_OUTPUT -> R.drawable.rounded_music_note_24
            BuiltInAction.PAGE_UP -> R.drawable.rounded_keyboard_arrow_down_24
            BuiltInAction.PAGE_DOWN -> R.drawable.rounded_keyboard_arrow_down_24
            BuiltInAction.SCROLL_TO_TOP -> R.drawable.rounded_keyboard_arrow_down_24
            BuiltInAction.SCROLL_TO_BOTTOM -> R.drawable.rounded_keyboard_arrow_down_24
            BuiltInAction.SWITCH_KEYBOARD -> R.drawable.rounded_keyboard_24
            BuiltInAction.OPEN_WIFI_SETTINGS -> R.drawable.rounded_wifi_24
            BuiltInAction.OPEN_BLUETOOTH_SETTINGS -> R.drawable.rounded_bluetooth_24
            BuiltInAction.OPEN_BATTERY_SETTINGS -> R.drawable.rounded_power_settings_new_24
            BuiltInAction.OPEN_DATA_USAGE -> R.drawable.rounded_wifi_24
            BuiltInAction.OPEN_ASSISTANT -> R.drawable.rounded_search_24
            BuiltInAction.OPEN_WEB_SEARCH -> R.drawable.rounded_search_24
            BuiltInAction.OPEN_APP_INFO -> R.drawable.rounded_info_24
            BuiltInAction.OPEN_TIMER -> R.drawable.rounded_timer_24
            BuiltInAction.OPEN_ALARMS -> R.drawable.rounded_alarm_24
            BuiltInAction.OPEN_HOTSPOT_SETTINGS -> R.drawable.rounded_wifi_24
            BuiltInAction.OPEN_DISPLAY_SETTINGS -> R.drawable.rounded_brightness_6_24
            BuiltInAction.OPEN_SOUND_SETTINGS -> R.drawable.rounded_volume_up_24
            BuiltInAction.OPEN_LOCATION_SETTINGS -> R.drawable.rounded_location_on_24
            BuiltInAction.OPEN_MODES_SETTINGS -> R.drawable.rounded_do_not_disturb_on_24
            BuiltInAction.OPEN_DEVELOPER_OPTIONS -> R.drawable.rounded_code_24
            BuiltInAction.DEV_LAYOUT_BOUNDS -> R.drawable.rounded_code_24
            BuiltInAction.DEV_PROFILE_RENDERING -> R.drawable.rounded_code_24
            BuiltInAction.DEV_GPU_OVERDRAW -> R.drawable.rounded_palette_24
            BuiltInAction.DEV_VIEW_UPDATES -> R.drawable.rounded_refresh_24
            BuiltInAction.DEV_LAYER_UPDATES -> R.drawable.rounded_code_24
            BuiltInAction.DEV_SHOW_REFRESH_RATE -> R.drawable.rounded_smartphone_24
            BuiltInAction.DEV_DEMO_MODE -> R.drawable.rounded_smartphone_24
            BuiltInAction.DEV_SHOW_TAPS -> R.drawable.rounded_touch_app_24
            BuiltInAction.DEV_POINTER_LOCATION -> R.drawable.rounded_location_on_24
            BuiltInAction.DEV_ANIMATION_SPEED -> R.drawable.rounded_refresh_24
            BuiltInAction.DEV_WIRELESS_DEBUGGING -> R.drawable.rounded_wifi_24
            BuiltInAction.DEV_STAY_AWAKE -> R.drawable.rounded_brightness_6_24
        }

    @DrawableRes
    fun moduleIconRes(module: ModuleType): Int =
        when (module) {
            ModuleType.NOW_PLAYING -> R.drawable.rounded_music_note_24
            ModuleType.CALENDAR -> R.drawable.rounded_calendar_today_24
            ModuleType.RECENT_APPS -> R.drawable.rounded_history_24
            ModuleType.CURRENT_APP -> R.drawable.rounded_settings_24
            ModuleType.MODES -> R.drawable.rounded_do_not_disturb_on_24
        }

    @DrawableRes
    fun ringIconRes(iconKey: String?): Int =
        when (iconKey) {
            "navigation", "compass" -> R.drawable.rounded_location_on_24
            "media", "music" -> R.drawable.rounded_music_note_24
            "bolt" -> R.drawable.rounded_flashlight_on_24
            "shortcut" -> R.drawable.rounded_open_in_new_24
            "calendar" -> R.drawable.rounded_calendar_today_24
            "search" -> R.drawable.rounded_search_24
            "home" -> R.drawable.rounded_home_24
            "sparkles" -> R.drawable.rounded_favorite_24
            "settings", "layers" -> R.drawable.rounded_settings_24
            else -> R.drawable.rounded_apps_24
        }

    @DrawableRes
    fun sliceIconRes(slice: PieSliceItem, ringIconKey: String? = null): Int =
        when (slice.kind) {
            SliceKind.ACTION -> slice.action?.let { actionIconRes(it) } ?: R.drawable.rounded_touch_app_24
            SliceKind.MODULE -> slice.module?.let { moduleIconRes(it) } ?: R.drawable.rounded_music_note_24
            SliceKind.RING -> ringIconRes(ringIconKey)
            SliceKind.APP -> R.drawable.rounded_apps_24
            SliceKind.SHORTCUT -> R.drawable.rounded_open_in_new_24
        }

    fun drawTintedDrawableRes(
        context: Context,
        canvas: Canvas,
        @DrawableRes resId: Int,
        cx: Float,
        cy: Float,
        sizePx: Float,
        tintColor: Int,
    ) {
        val base =
            drawableCache.getOrPut(resId) {
                ContextCompat.getDrawable(context, resId)?.mutate() ?: return
            }
        val d = base.constantState?.newDrawable()?.mutate() ?: base.mutate()
        val wrapped = DrawableCompat.wrap(d)
        DrawableCompat.setTint(wrapped, tintColor)
        val half = (sizePx * 0.5f).roundToInt().coerceAtLeast(1)
        wrapped.setBounds(
            (cx - half).roundToInt(),
            (cy - half).roundToInt(),
            (cx + half).roundToInt(),
            (cy + half).roundToInt(),
        )
        wrapped.draw(canvas)
    }

    fun drawSliceIcon(
        context: Context,
        canvas: Canvas,
        slice: PieSliceItem,
        cx: Float,
        cy: Float,
        sizePx: Float,
        tintColor: Int,
        ringIconKey: String? = null,
    ) {
        if (slice.kind == SliceKind.APP || slice.kind == SliceKind.SHORTCUT) {
            val pkg = slice.appPackage
            if (!pkg.isNullOrBlank()) {
                val drawable = PieAppAndShortcutRepository.loadAppIcon(context, pkg)
                if (drawable != null) {
                    drawDrawableClippedCircle(canvas, drawable, cx, cy, sizePx * 0.56f)
                    return
                }
            }
        }
        drawTintedDrawableRes(context, canvas, sliceIconRes(slice, ringIconKey), cx, cy, sizePx, tintColor)
    }

    fun drawSliderIcon(
        context: Context,
        canvas: Canvas,
        kind: SliderKind,
        cx: Float,
        cy: Float,
        sizePx: Float,
        tintColor: Int,
    ) {
        val resId =
            when (kind) {
                SliderKind.BRIGHTNESS -> R.drawable.rounded_brightness_6_24
                SliderKind.MEDIA_VOLUME -> R.drawable.rounded_volume_up_24
                SliderKind.RING_VOLUME -> R.drawable.rounded_notifications_24
                SliderKind.ALARM_VOLUME -> R.drawable.rounded_alarm_24
                SliderKind.FLASHLIGHT -> R.drawable.rounded_flashlight_on_24
                SliderKind.MEDIA_SEEK -> R.drawable.rounded_play_arrow_24
                SliderKind.OFF -> return
            }
        drawTintedDrawableRes(context, canvas, resId, cx, cy, sizePx, tintColor)
    }

    fun drawRadialModuleIcon(
        context: Context,
        canvas: Canvas,
        node: PieModuleDataProvider.RadialModuleNode,
        cx: Float,
        cy: Float,
        sizePx: Float,
        tintColor: Int,
    ) {
        if (node.glyph == PieModuleDataProvider.RadialGlyph.APP_ICON && !node.appPackage.isNullOrBlank()) {
            val drawable = PieAppAndShortcutRepository.loadAppIcon(context, node.appPackage)
            if (drawable != null) {
                drawDrawableClippedCircle(canvas, drawable, cx, cy, sizePx * 0.60f)
                return
            }
        }
        if (node.glyph == PieModuleDataProvider.RadialGlyph.CUSTOM_ICON && node.customDrawable != null) {
            val half = (sizePx * 0.52f).toInt().coerceAtLeast(1)
            val d = node.customDrawable.mutate()
            d.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
            d.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
            d.draw(canvas)
            return
        }
        val resId =
            when (node.glyph) {
                PieModuleDataProvider.RadialGlyph.PREV -> R.drawable.rounded_skip_previous_24
                PieModuleDataProvider.RadialGlyph.PLAY -> R.drawable.rounded_play_arrow_24
                PieModuleDataProvider.RadialGlyph.PAUSE -> R.drawable.rounded_pause_24
                PieModuleDataProvider.RadialGlyph.NEXT -> R.drawable.rounded_skip_next_24
                PieModuleDataProvider.RadialGlyph.HEART, PieModuleDataProvider.RadialGlyph.CUSTOM_ICON -> R.drawable.rounded_favorite_24
                PieModuleDataProvider.RadialGlyph.CALENDAR -> R.drawable.rounded_calendar_today_24
                PieModuleDataProvider.RadialGlyph.PLUS -> R.drawable.rounded_add_24
                PieModuleDataProvider.RadialGlyph.DIRECTIONS -> R.drawable.rounded_location_on_24
                PieModuleDataProvider.RadialGlyph.LINK -> R.drawable.rounded_link_24
                PieModuleDataProvider.RadialGlyph.SHARE -> R.drawable.rounded_share_24
                PieModuleDataProvider.RadialGlyph.OPEN -> R.drawable.rounded_open_in_new_24
                PieModuleDataProvider.RadialGlyph.APP_ICON -> R.drawable.rounded_apps_24
                PieModuleDataProvider.RadialGlyph.FORCE_STOP -> R.drawable.rounded_stop_circle_24
                PieModuleDataProvider.RadialGlyph.APP_INFO -> R.drawable.rounded_info_24
                PieModuleDataProvider.RadialGlyph.SPLIT_SCREEN -> R.drawable.rounded_splitscreen_24
                PieModuleDataProvider.RadialGlyph.NOTIFICATIONS -> R.drawable.rounded_notifications_24
                PieModuleDataProvider.RadialGlyph.MEDIA_OUTPUT -> R.drawable.rounded_volume_up_24
                PieModuleDataProvider.RadialGlyph.MODE_ON -> R.drawable.rounded_do_not_disturb_on_24
                PieModuleDataProvider.RadialGlyph.MODE_OFF -> R.drawable.rounded_notifications_24
                PieModuleDataProvider.RadialGlyph.MODE_BEDTIME -> R.drawable.rounded_bedtime_24
                PieModuleDataProvider.RadialGlyph.MODE_DRIVING -> R.drawable.rounded_directions_car_24
                PieModuleDataProvider.RadialGlyph.MODES_SETTINGS -> R.drawable.rounded_settings_24
            }
        drawTintedDrawableRes(context, canvas, resId, cx, cy, sizePx, tintColor)
    }

    fun drawDrawableClippedCircle(
        canvas: Canvas,
        drawable: Drawable,
        cx: Float,
        cy: Float,
        radius: Float,
    ) {
        val clip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
        val r = radius.toInt().coerceAtLeast(1)
        canvas.save()
        canvas.clipPath(clip)
        drawable.setBounds((cx - r).toInt(), (cy - r).toInt(), (cx + r).toInt(), (cy + r).toInt())
        drawable.draw(canvas)
        canvas.restore()
    }

    fun drawBitmapClippedCircle(
        canvas: Canvas,
        bitmap: Bitmap,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Int = 255,
    ) {
        val clip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
        val dst = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val side = minOf(bitmap.width, bitmap.height)
        val srcLeft = (bitmap.width - side) / 2
        val srcTop = (bitmap.height - side) / 2
        val src = Rect(srcLeft, srcTop, srcLeft + side, srcTop + side)
        bitmapPaint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawBitmap(bitmap, src, dst, bitmapPaint)
        canvas.restore()
    }

    fun drawBitmapClippedRoundedRect(
        canvas: Canvas,
        bitmap: Bitmap,
        cx: Float,
        cy: Float,
        size: Float,
        cornerRadius: Float,
        alpha: Int = 255,
    ) {
        val half = size * 0.5f
        val dst = RectF(cx - half, cy - half, cx + half, cy + half)
        val clip = Path().apply { addRoundRect(dst, cornerRadius, cornerRadius, Path.Direction.CW) }
        val side = minOf(bitmap.width, bitmap.height)
        val srcLeft = (bitmap.width - side) / 2
        val srcTop = (bitmap.height - side) / 2
        val src = Rect(srcLeft, srcTop, srcLeft + side, srcTop + side)
        bitmapPaint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawBitmap(bitmap, src, dst, bitmapPaint)
        canvas.restore()
    }
}
