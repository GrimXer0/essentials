/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Background Services & Receivers
 * File: PieControlTileService.kt
 * Description: Quick Settings tile service to toggle the Pie Control radial menu.
 */

package com.sameerasw.essentials.services.tiles

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import androidx.annotation.RequiresApi
import com.sameerasw.essentials.R
import com.sameerasw.essentials.data.repository.SettingsRepository
import com.sameerasw.essentials.utils.PermissionUtils

@RequiresApi(Build.VERSION_CODES.N)
class PieControlTileService : BaseTileService() {
    private val settings by lazy { SettingsRepository(this) }

    override fun getTileLabel(): String = getString(R.string.feat_pie_control_title)

    override fun getTileSubtitle(): String =
        getString(
            if (isEnabled()) {
                R.string.on
            } else {
                R.string.off
            },
        )

    override fun hasFeaturePermission(): Boolean = PermissionUtils.isPieAccessibilityServiceEnabled(this)

    override fun getTileIcon(): Icon = Icon.createWithResource(this, R.drawable.rounded_radial_menu_24)

    override fun getTileState(): Int = if (isEnabled()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

    override fun onTileClick() {
        settings.putBoolean(SettingsRepository.KEY_PIE_CONTROL_ENABLED, !isEnabled())
    }

    private fun isEnabled(): Boolean =
        settings.getBoolean(SettingsRepository.KEY_PIE_CONTROL_ENABLED, false)
}
