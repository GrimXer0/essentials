/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerProfiles.kt
 * Description: Install profiles (ported from InstallerX Revived's config/profile system). A
 * profile bundles install behaviour (dialog flow, deletions, display chips, signature policy,
 * biometric gate) and is applied automatically when one of its scope apps launches the
 * installer. The Default profile applies to every other source.
 */

package com.sameerasw.essentials.installer

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

/** How the installer dialog chain behaves for a profile (InstallerX: InstallMode subset). */
enum class ProfileInstallMode {
    /** Show the prepare dialog and wait for the Install tap (InstallerX: Dialog). */
    CONFIRM,

    /** Skip the dialogs and start the install immediately (InstallerX: AutoDialog). */
    AUTO,

    /** Start immediately and keep running with a notification while dismissed (InstallerX: AutoNotification). */
    BACKGROUND,
}

/**
 * One install profile.
 *
 * @param id [String] Stable id; [InstallerProfileStore.DEFAULT_ID] is the protected default.
 * @param name [String] Display name (blank on the default profile, which renders "Default").
 * @param description [String] Optional note shown on the profile card.
 * @param scopes [List] Source packages this profile applies to (apps launching the installer).
 * @param installMode [ProfileInstallMode] Dialog flow for installs from scope apps.
 * @param autoDelete [Boolean] Delete the staged APK files after a successful install.
 * @param displaySdk [Boolean] Show the SDK info chip in the prepare dialog.
 * @param displaySize [Boolean] Show the size info chip in the prepare dialog.
 * @param selectAllApps [Boolean] Auto-select every package of a multi-APK drop.
 * @param blockSignatureMismatch [Boolean] Refuse updates signed by a different key.
 * @param requireBiometric [Boolean] Ask for biometric auth before committing an install.
 * @param usePrivileged [Boolean] Install through the privileged shell (Shizuku/Shevery/root):
 * silent installs without the system confirmation UI.
 * @param grantAllPermissions [Boolean] Pre-grant every runtime permission the app requests.
 * @param forceDowngrade [Boolean] Allow installing older versions over newer ones.
 * @param bypassLowTargetSdk [Boolean] Ignore the low target-sdk install block.
 * @param allUsers [Boolean] Install for every user/profile on the device.
 */
data class InstallerProfile(
    val id: String,
    val name: String = "",
    val description: String = "",
    val scopes: List<String> = emptyList(),
    val installMode: ProfileInstallMode = ProfileInstallMode.CONFIRM,
    val autoDelete: Boolean = false,
    val displaySdk: Boolean = false,
    val displaySize: Boolean = false,
    val selectAllApps: Boolean = true,
    val blockSignatureMismatch: Boolean = false,
    val requireBiometric: Boolean = false,
    val usePrivileged: Boolean = false,
    val grantAllPermissions: Boolean = false,
    val forceDowngrade: Boolean = false,
    val bypassLowTargetSdk: Boolean = false,
    val allUsers: Boolean = false,
) {
    val isDefault: Boolean get() = id == InstallerProfileStore.DEFAULT_ID
}

/** Persistence + resolution for [InstallerProfile]s (JSON in the installer prefs file). */
object InstallerProfileStore {
    const val DEFAULT_ID = "default"

    private const val PREFS = "installer_prefs"
    private const val KEY_PROFILES = "installer_profiles"
    private val gson = Gson()

    fun loadAll(context: Context): MutableList<InstallerProfile> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROFILES, null)
        val stored =
            raw?.let {
                runCatching {
                    gson.fromJson<MutableList<InstallerProfile>>(
                        it,
                        object : TypeToken<MutableList<InstallerProfile>>() {}.type,
                    )
                }.getOrNull()
            } ?: mutableListOf()
        val result = stored.filter { it.id != DEFAULT_ID }.toMutableList()
        val default =
            stored.firstOrNull { it.id == DEFAULT_ID }
                ?: seedDefaultProfile(context).also {
                    // Persist immediately so later global-toggle changes do not drift it.
                    saveAll(context, listOf(it) + result)
                }
        result.add(0, default)
        return result
    }

    fun saveAll(
        context: Context,
        profiles: List<InstallerProfile>,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILES, gson.toJson(profiles))
            .apply()
    }

    fun upsert(
        context: Context,
        profile: InstallerProfile,
    ) {
        val list = loadAll(context)
        val index = list.indexOfFirst { it.id == profile.id }
        if (index >= 0) {
            list[index] = profile
        } else {
            list += profile
        }
        saveAll(context, list)
    }

    fun delete(
        context: Context,
        id: String,
    ) {
        if (id == DEFAULT_ID) return
        saveAll(context, loadAll(context).filterNot { it.id == id })
    }

    fun createDraft(): InstallerProfile =
        InstallerProfile(id = UUID.randomUUID().toString(), name = "")

    /** First custom profile whose scope contains [sourcePackage], else the default profile. */
    fun resolve(
        context: Context,
        sourcePackage: String?,
    ): InstallerProfile {
        val all = loadAll(context)
        sourcePackage?.let { src ->
            all.firstOrNull { !it.isDefault && it.scopes.contains(src) }?.let { return it }
        }
        return all.first { it.isDefault }
    }

    /** Seeds the Default profile from the legacy global installer toggles. */
    private fun seedDefaultProfile(context: Context): InstallerProfile {
        val installerPrefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return InstallerProfile(
            id = DEFAULT_ID,
            installMode = ProfileInstallMode.CONFIRM,
            autoDelete = installerPrefs.getBoolean("auto_delete", false),
            displaySdk = installerPrefs.getBoolean("display_sdk", false),
            displaySize = installerPrefs.getBoolean("display_size", false),
        )
    }
}
