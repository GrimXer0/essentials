/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: PackageAnalyzer.kt
 * Description: Reads install metadata (identity, versions, icon, permissions, signing, update
 * state) out of an APK archive, mirroring the analysis stage of InstallerX Revived.
 */

package com.sameerasw.essentials.installer

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

/** Extracts everything the install dialog needs to display about an [ApkSet]. */
object PackageAnalyzer {
    /**
     * Analyzes the base APK of [set] and compares it against the installed package (if any).
     *
     * @param context [Context] Any context.
     * @param set [ApkSet] Resolved install source.
     * @return [PackageAnalysis?] Null when the archive cannot be parsed at all.
     */
    @Suppress("DEPRECATION")
    fun analyze(
        context: Context,
        set: ApkSet,
    ): PackageAnalysis? {
        val pm = context.packageManager
        var flags = PackageManager.GET_PERMISSIONS
        flags =
            flags or
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    PackageManager.GET_SIGNING_CERTIFICATES
                } else {
                    PackageManager.GET_SIGNATURES
                }

        val archive =
            runCatching {
                pm.getPackageArchiveInfo(set.base.absolutePath, flags)
            }.getOrNull() ?: return null
        val ai = archive.applicationInfo ?: return null
        // Make the archive resolvable for labels/icons.
        ai.sourceDir = set.base.absolutePath
        ai.publicSourceDir = set.base.absolutePath

        val packageName = archive.packageName ?: ai.packageName ?: return null
        val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrElse { packageName }
        val icon: Drawable? = runCatching { pm.getApplicationIcon(ai) }.getOrNull()

        val versionCode =
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                archive.longVersionCode
            } else {
                archive.versionCode.toLong()
            }

        val permissions = readPermissions(pm, archive.requestedPermissions)

        val installed =
            runCatching { pm.getPackageInfo(packageName, flags) }.getOrNull()

        val installedVersionCode =
            installed?.let {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    it.longVersionCode
                } else {
                    it.versionCode.toLong()
                }
            }

        val signerState =
            when {
                installed == null -> 0 // new install — nothing to compare
                else -> sameSignerState(archive, installed)
            }

        return PackageAnalysis(
            apkSet = set,
            packageName = packageName,
            label = label,
            versionName = archive.versionName,
            versionCode = versionCode,
            minSdk = ai.minSdkVersion,
            targetSdk = ai.targetSdkVersion,
            icon = icon,
            permissions = permissions,
            installedVersionName = installed?.versionName,
            installedVersionCode = installedVersionCode,
            isUpdate = installed != null,
            isDowngrade = installedVersionCode != null && versionCode < installedVersionCode,
            signatureMismatch = signerState == 2,
            signatureMatch = signerState == 1,
            signatureUnknown = signerState == 3,
            isSystemApp =
                installed?.applicationInfo?.let {
                    (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                } ?: false,
            installedMinSdk = installed?.applicationInfo?.minSdkVersion ?: 0,
            installedTargetSdk = installed?.applicationInfo?.targetSdkVersion ?: 0,
            installedSize = installed?.let { installedSize(it) } ?: 0L,
        )
    }

    /** Approximates the installed package footprint from its APK files on disk. */
    private fun installedSize(info: PackageInfo): Long =
        runCatching {
            val ai = info.applicationInfo ?: return 0L
            val files =
                listOfNotNull(ai.sourceDir, ai.publicSourceDir) +
                    (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) ai.splitSourceDirs.orEmpty() else emptyArray())
            files.map { java.io.File(it) }.distinct().sumOf { if (it.exists()) it.length() else 0L }
        }.getOrDefault(0L)

    /**
     * Compares archive and installed signers.
     *
     * @return 0 not comparable here, 1 match, 2 mismatch, 3 undecidable.
     */
    private fun sameSignerState(
        archive: PackageInfo,
        installed: PackageInfo,
    ): Int {
        val archiveCert = firstSignerCertificate(archive)
        val installedCert = firstSignerCertificate(installed)
        if (archiveCert == null || installedCert == null) return 3
        return if (archiveCert.contentEquals(installedCert)) 1 else 2
    }

    @Suppress("DEPRECATION")
    private fun readPermissions(
        pm: PackageManager,
        requested: Array<out String>?,
    ): List<PermissionEntry> =
        requested
            ?.distinct()
            ?.map { name ->
                val info = runCatching { pm.getPermissionInfo(name, 0) }.getOrNull()
                PermissionEntry(
                    name = name,
                    label =
                        info?.loadLabel(pm)?.toString()?.ifBlank { null }
                            ?: prettifyPermission(name),
                    description =
                        info?.loadDescription(pm)?.toString()?.ifBlank { null },
                )
            }
            ?.sortedWith(compareBy({ it.label.startsWith("Unknown") }, { it.label.lowercase() }))
            .orEmpty()

    /** Turns android.permission.USE_X into "Use X" when no framework label exists. */
    private fun prettifyPermission(name: String): String {
        val last = name.substringAfterLast('.').replace('_', ' ').lowercase()
        return last.replaceFirstChar { it.uppercase() }
    }

    @Suppress("DEPRECATION")
    private fun firstSignerCertificate(info: PackageInfo): ByteArray? {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                val signers =
                    if (signingInfo.hasMultipleSigners()) {
                        signingInfo.apkContentsSigners
                    } else {
                        signingInfo.signingCertificateHistory
                    }
                signers?.firstOrNull()?.let { return it.toByteArray() }
            }
        }
        return info.signatures?.firstOrNull()?.toByteArray()
    }
}
