/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerAccess.kt
 * Description: Automatic installer access management. When the package installer feature is
 * switched on and a privileged manager (Shizuku / Shevery / root) is granted, Essentials
 * silently grants itself the "install unknown apps" app-op, registers as the default package
 * installer role holder where the platform supports it, and clears competing installers'
 * preferred-activity pins; all of it is reverted when the feature is switched off.
 */

package com.sameerasw.essentials.installer

import android.content.Context
import android.util.Log
import com.sameerasw.essentials.utils.ShellUtils

object InstallerAccess {
    private const val TAG = "InstallerAccess"
    private const val PACKAGE_INSTALLER_ROLE = "android.app.role.PACKAGE_INSTALLER"

    private const val APK_QUERY =
        "cmd package query-activities --brief -a android.intent.action.VIEW " +
            "-d 'content://test/test.apk' -t application/vnd.android.package-archive"

    /** True when a privileged manager can perform the automatic setup right now. */
    fun canManage(context: Context): Boolean =
        runCatching { ShellUtils.isAvailable(context) && ShellUtils.hasPermission(context) }.getOrDefault(false)

    /**
     * Applies the access state for the feature toggle. Every step is best-effort: unsupported
     * platforms (no role, no manager) degrade to the ordinary user-driven flow.
     *
     * @param context [Context] Any context.
     * @param enabled [Boolean] Feature enabled (grant + default) or disabled (revert).
     */
    fun apply(context: Context, enabled: Boolean) {
        if (!canManage(context)) return
        val pkg = context.packageName
        runCatching {
            // 1. Unknown-sources app-op (the plain-session path needs it; privileged path does not).
            exec(context, "appops set $pkg REQUEST_INSTALL_PACKAGES ${if (enabled) "allow" else "deny"}")

            // 2. Default installer role where the platform declares it (silently skipped otherwise).
            exec(
                context,
                "cmd role ${if (enabled) "add" else "remove"}-role-holder --user 0 " +
                    "$PACKAGE_INSTALLER_ROLE $pkg",
            )

            // 3. Drop other installers' preferred pins so the OS chooser offers Essentials again.
            clearCompetingPreferences(context, pkg)
        }.onFailure { Log.w(TAG, "apply($enabled) failed", it) }
    }

    private fun clearCompetingPreferences(
        context: Context,
        self: String,
    ) {
        val out = exec(context, APK_QUERY).out
        val competitors =
            Regex("""\s([a-zA-Z][a-zA-Z0-9_.]*)/([a-zA-Z][a-zA-Z0-9_.$]*)""")
                .findAll(out)
                .map { it.groupValues[1] }
                .filter { it != self && it != "android" }
                .distinct()
        competitors.forEach { exec(context, "cmd package clear-package-preferred-activities $it") }
    }

    private data class ExecResult(val exit: Int, val out: String)

    private fun exec(
        context: Context,
        command: String,
    ): ExecResult {
        val proc =
            runCatching {
                ShellUtils.newProcess(context, arrayOf("sh", "-c", command), null, notifyOnError = false)
            }.getOrNull() ?: return ExecResult(-1, "")
        return try {
            val out = runCatching { proc.inputStream.readBytes().decodeToString() }.getOrDefault("")
            runCatching { proc.errorStream.readBytes() }
            ExecResult(runCatching { proc.waitFor() }.getOrDefault(-1), out)
        } finally {
            runCatching { proc.destroy() }
        }
    }
}
