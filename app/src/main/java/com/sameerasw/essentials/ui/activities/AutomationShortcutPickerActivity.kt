/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Application Activities
 * File: AutomationShortcutPickerActivity.kt
 * Description: Launcher ACTION_CREATE_SHORTCUT picker for DIY App Shortcut automations.
 */

package com.sameerasw.essentials.ui.activities

import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.R
import com.sameerasw.essentials.domain.diy.Automation
import com.sameerasw.essentials.domain.diy.DIYRepository
import com.sameerasw.essentials.domain.diy.Trigger
import com.sameerasw.essentials.translation.TranslatableText
import com.sameerasw.essentials.ui.core.cards.IconToggleItem
import com.sameerasw.essentials.ui.core.containers.RoundedCardContainer
import com.sameerasw.essentials.ui.theme.EssentialsTheme

class AutomationShortcutPickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DIYRepository.init(applicationContext)

        val shortcuts =
            DIYRepository.automations.value.filter {
                it.type == Automation.Type.TRIGGER && it.trigger is Trigger.AppShortcut
            }

        setContent {
            EssentialsTheme {
                ShortcutPickerScreen(
                    automations = shortcuts,
                    onSelect = ::returnShortcutResult,
                )
            }
        }
    }

    private fun returnShortcutResult(automation: Automation) {
        val trigger = automation.trigger as? Trigger.AppShortcut
        val label =
            trigger?.label?.trim().orEmpty().ifEmpty {
                getString(R.string.diy_trigger_app_shortcut)
            }
        val launchIntent =
            Intent(this, ActionShortcutActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra(ActionShortcutActivity.EXTRA_AUTOMATION_ID, automation.id)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }

        val resultIntent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val shortcutManager = getSystemService(ShortcutManager::class.java)
                val info =
                    ShortcutInfo
                        .Builder(this, "diy_shortcut_${automation.id}")
                        .setShortLabel(label)
                        .setLongLabel(label)
                        .setIcon(Icon.createWithResource(this, R.drawable.rounded_rocket_launch_24))
                        .setIntent(launchIntent)
                        .build()
                shortcutManager?.createShortcutResultIntent(info) ?: Intent()
            } else {
                Intent()
            }

        // Also populate standard ACTION_CREATE_SHORTCUT extras so non-launcher apps
        // (e.g. Sensu, Tasker, gesture/button apps) can read and launch the shortcut.
        @Suppress("DEPRECATION")
        resultIntent.apply {
            putExtra(Intent.EXTRA_SHORTCUT_INTENT, launchIntent)
            putExtra(Intent.EXTRA_SHORTCUT_NAME, label)
            putExtra(
                Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                Intent.ShortcutIconResource.fromContext(
                    this@AutomationShortcutPickerActivity,
                    R.drawable.rounded_rocket_launch_24,
                ),
            )
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortcutPickerScreen(
    automations: List<Automation>,
    onSelect: (Automation) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { TranslatableText(R.string.diy_trigger_app_shortcut) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (automations.isEmpty()) {
                TranslatableText(
                    stringResId = R.string.diy_app_shortcut_picker_empty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                RoundedCardContainer(spacing = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    automations.forEach { automation ->
                        val label =
                            (automation.trigger as? Trigger.AppShortcut)
                                ?.label
                                ?.ifBlank { null }
                                ?: stringResource(R.string.diy_trigger_app_shortcut)
                        IconToggleItem(
                            iconRes = R.drawable.rounded_rocket_launch_24,
                            title = label,
                            description =
                                automation.actionList
                                    .firstOrNull()
                                    ?.let { stringResource(it.title) },
                            showToggle = false,
                            onClick = { onSelect(automation) },
                        )
                    }
                }
            }
        }
    }
}
