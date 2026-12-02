/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Application Activities
 * File: ActionShortcutActivity.kt
 * Description: Activity component for ActionShortcutActivity.kt.
 */

package com.sameerasw.essentials.ui.activities

import com.sameerasw.essentials.R
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.sameerasw.essentials.domain.diy.Automation
import com.sameerasw.essentials.domain.diy.DIYRepository
import com.sameerasw.essentials.services.automation.executors.CombinedActionExecutor
import kotlinx.coroutines.launch

class ActionShortcutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        DIYRepository.init(applicationContext)
        val automationId = intent.getStringExtra(EXTRA_AUTOMATION_ID)
        val automation =
            if (!automationId.isNullOrBlank()) {
                DIYRepository.getAutomation(automationId)?.takeIf { it.isEnabled }
            } else {
                DIYRepository.automations.value.find { it.type == Automation.Type.ACTION_SHORTCUT }
            }

        if (automation != null && automation.actionList.isNotEmpty()) {
            lifecycleScope.launch {
                CombinedActionExecutor.executeAll(applicationContext, automation.actionList)
                finish()
            }
        } else {
            Toast
                .makeText(this, getString(R.string.action_shortcut_not_configured), Toast.LENGTH_SHORT)
                .show()
            finish()
        }
    }

    companion object {
        const val EXTRA_AUTOMATION_ID = "automation_id"
    }
}
