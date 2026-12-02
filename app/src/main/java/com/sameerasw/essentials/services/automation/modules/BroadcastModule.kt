/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Background Services & Receivers
 * File: BroadcastModule.kt
 * Description: Automation module listening for custom broadcast intents to fire matching triggers.
 */

package com.sameerasw.essentials.services.automation.modules

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.sameerasw.essentials.domain.diy.Automation
import com.sameerasw.essentials.domain.diy.Trigger
import com.sameerasw.essentials.services.automation.executors.CombinedActionExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch

class BroadcastModule : AutomationModule {
    companion object {
        const val ID = "broadcast_module"
    }

    override val id: String = ID

    @Volatile
    private var automations: List<Automation> = emptyList()
    private val scope = CoroutineScope(Dispatchers.IO)
    private var appContext: Context? = null
    private var isStarted = false
    private var registeredActions: Set<String> = emptySet()

    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                val action = intent.action ?: return
                val extras = intent.extras
                val matching =
                    automations.filter { automation ->
                        if (automation.type != Automation.Type.TRIGGER) return@filter false
                        val trigger = automation.trigger as? Trigger.BroadcastIntent ?: return@filter false
                        val key = trigger.extraKey.trim()
                        val hasExtra = key.isNotEmpty() && extras != null && extras.containsKey(key)
                        @Suppress("DEPRECATION")
                        val actualValue = if (hasExtra) extras.get(key)?.toString() else null
                        trigger.matches(action, hasExtra, actualValue)
                    }
                if (matching.isEmpty()) return
                scope.launch {
                    matching.forEach { automation ->
                        CombinedActionExecutor.executeAll(context, automation.actionList)
                    }
                }
            }
        }

    @Synchronized
    override fun start(context: Context) {
        appContext = context.applicationContext
        isStarted = true
        syncReceiver()
    }

    @Synchronized
    override fun stop(context: Context) {
        isStarted = false
        unregisterReceiver(context.applicationContext)
        registeredActions = emptySet()
        scope.coroutineContext.cancelChildren()
    }

    @Synchronized
    override fun updateAutomations(automations: List<Automation>) {
        this.automations = automations
        if (isStarted) {
            syncReceiver()
        }
    }

    private fun syncReceiver() {
        val context = appContext ?: return
        val desiredActions =
            automations
                .asSequence()
                .filter { it.type == Automation.Type.TRIGGER }
                .mapNotNull { (it.trigger as? Trigger.BroadcastIntent)?.action?.trim() }
                .filter { it.isNotEmpty() }
                .toSet()

        if (desiredActions == registeredActions) return

        if (registeredActions.isNotEmpty()) {
            unregisterReceiver(context)
        }
        registeredActions = desiredActions

        if (desiredActions.isNotEmpty()) {
            val filter =
                IntentFilter().apply {
                    desiredActions.forEach { addAction(it) }
                }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }
    }

    private fun unregisterReceiver(context: Context) {
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Exception) {
            // Receiver was not registered
        }
    }
}
