/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerModels.kt
 * Description: Data models for parsed install sources, analyzed packages and component aliases
 * used by the built-in package installer (ported from InstallerX Revived).
 */

package com.sameerasw.essentials.installer

import android.graphics.drawable.Drawable
import java.io.File

/** Names of the [android.content.pm.PackageManager] manifest components toggled with the feature. */
object InstallerComponents {
    /**
     * Activity alias that carries all install-related intent filters. Toggling the feature
     * enables/disables this alias so the app can opt out of the system install chooser.
     */
    const val INTENT_ALIAS_CLASS =
        "com.sameerasw.essentials.ui.features.system.InstallerActivityAlias"
}

/**
 * A resolved install source: one base APK plus its split APKs (config.arm64_v8a.apk, etc.).
 *
 * @param base [File] The base APK of the set.
 * @param splits [List] Split APKs that belong to the same package as the base.
 */
data class ApkSet(
    val base: File,
    val splits: List<File> = emptyList(),
    val containerName: String? = null,
) {
    val allFiles: List<File> get() = listOf(base) + splits

    val totalSize: Long get() = allFiles.sumOf { it.length() }

    /** True when this set came from an archive container (XAPK/APKS/APKM/ZIP). */
    val isArchivedSource: Boolean get() = containerName != null
}

/**
 * A single requested permission with a human readable label/description when resolvable.
 *
 * @param name [String] Permission id, e.g. android.permission.CAMERA.
 * @param label [String] Human readable label or prettified fallback.
 * @param description [String?] Human readable description when available.
 */
data class PermissionEntry(
    val name: String,
    val label: String,
    val description: String?,
)

/**
 * Everything the install dialog shows about a parsed package set.
 *
 * @param apkSet [ApkSet] The source this analysis belongs to.
 * @param packageName [String] Package id of the archive.
 * @param label [String] App label inside the archive.
 * @param versionName [String?] Archive version name.
 * @param versionCode [Long] Archive version code.
 * @param minSdk [Int] Minimum SDK of the archive.
 * @param targetSdk [Int] Target SDK of the archive.
 * @param icon [Drawable?] Launcher icon stored inside the archive.
 * @param permissions [List] Requested permissions with labels.
 * @param installedVersionName [String?] Currently installed version name, when updated.
 * @param installedVersionCode [Long?] Currently installed version code, when updated.
 * @param isUpdate [Boolean] True when the package is already installed.
 * @param isDowngrade [Boolean] True when the archive version is older than installed.
 * @param signatureMismatch [Boolean] True when the archive is signed by a different key.
 * @param isSystemApp [Boolean] True when the installed package is a system app.
 */
data class PackageAnalysis(
    val apkSet: ApkSet,
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val icon: Drawable?,
    val permissions: List<PermissionEntry>,
    val installedVersionName: String?,
    val installedVersionCode: Long?,
    val isUpdate: Boolean,
    val isDowngrade: Boolean,
    val signatureMismatch: Boolean,
    val isSystemApp: Boolean,
    /** True when signature comparison ran and matched (updates only). */
    val signatureMatch: Boolean = false,
    /** True when the installed package cannot be compared (older signing info). */
    val signatureUnknown: Boolean = false,
    val installedMinSdk: Int = 0,
    val installedTargetSdk: Int = 0,
    val installedSize: Long = 0L,
) {
    /** Archive is byte-identical in version to the installed app. */
    val isIdentical: Boolean
        get() =
            isUpdate &&
                versionCode == installedVersionCode &&
                versionName == installedVersionName

    /** minSdk higher than the device can provide. */
    val isIncompatibleSdk: Boolean get() = minSdk > android.os.Build.VERSION.SDK_INT

    /** Source file name shown in the choice list. */
    val fileName: String get() = apkSet.base.name
}

/** Installed-package snapshot used by the uninstall dialog chain. */
data class UninstallInfo(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long?,
    val icon: Drawable?,
    val isSystemApp: Boolean,
)
