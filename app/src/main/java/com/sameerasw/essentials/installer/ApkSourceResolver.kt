/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: ApkSourceResolver.kt
 * Description: Materializes incoming content/file URIs into local files and expands bundle
 * archives (XAPK, APKS, APKM, plain ZIP) into base + split APK sets, ported from the
 * source-resolution pipeline of InstallerX Revived.
 */

package com.sameerasw.essentials.installer

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import java.io.File
import java.util.zip.ZipFile

/** Turns install intents' URIs into concrete [ApkSet]s ready for analysis/installation. */
object ApkSourceResolver {
    private const val TAG = "ApkSourceResolver"
    private const val MAX_ARCHIVE_DEPTH = 3

    private val ARCHIVE_EXTS = setOf("xapk", "apks", "apkm", "zip")

    /**
     * Resolves every given URI into APK sets. Files are copied into a private timestamped cache
     * directory; stale runs from previous launches are cleaned up first.
     *
     * @param context [Context] Any context.
     * @param uris [List] URIs coming from the VIEW/INSTALL_PACKAGE/SEND intents.
     * @return [List] Flattened list of independent APK sets (one install per set).
     */
    fun resolve(
        context: Context,
        uris: List<Uri>,
    ): List<ApkSet> {
        cleanupStale(context)
        val runDir = File(context.cacheDir, "installer/${System.currentTimeMillis()}")
        runDir.mkdirs()

        val sets = mutableListOf<ApkSet>()
        for (uri in uris) {
            val file =
                try {
                    materialize(context, uri, runDir)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to materialize $uri", e)
                    null
                } ?: continue
            val ext = file.extension.lowercase()
            if (ext == "apk") {
                sets += ApkSet(file)
            } else {
                expandArchive(file, File(runDir, "ex_${file.nameWithoutExtension}"), context, 0, sets)
            }
        }
        return sets
    }

    /** Deletes installer cache directories left behind by previous launches. */
    fun cleanupStale(context: Context) {
        val root = File(context.cacheDir, "installer")
        root.listFiles()?.forEach { old ->
            runCatching { old.deleteRecursively() }
        }
    }

    /** Copies a content:// URI (or adopts a file:// path) into [dir]. */
    private fun materialize(
        context: Context,
        uri: Uri,
        dir: File,
    ): File? =
        when (uri.scheme) {
            "file" -> uri.path?.let { File(it) }?.takeIf { it.isFile }
            "content" -> {
                val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "package.apk"
                val safe = name.replace(Regex("[^A-Za-z0-9. _()-]"), "_")
                val dest = File(dir, safe)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
                } ?: return null
                dest
            }

            else -> null
        }

    private fun queryDisplayName(
        context: Context,
        uri: Uri,
    ): String? =
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }

    /**
     * Extracts a bundle archive and collects every APK set inside it, recursing into nested
     * archives (an .apks inside a .zip etc.) up to [MAX_ARCHIVE_DEPTH].
     */
    private fun expandArchive(
        archive: File,
        destDir: File,
        context: Context,
        depth: Int,
        out: MutableList<ApkSet>,
    ) {
        if (depth > MAX_ARCHIVE_DEPTH) return
        val ok = unzip(archive, destDir)
        archive.delete()
        if (!ok) return
        val container = archive.name

        // Nested archives first (APKS inside XAPK etc.)
        val nested =
            destDir.walkTopDown()
                .filter { it.isFile && it.extension.lowercase() in ARCHIVE_EXTS }
                .toList()
        nested.forEachIndexed { index, nestedFile ->
            expandArchive(nestedFile, File(destDir, "nested_$index"), context, depth + 1, out)
        }

        val apks =
            destDir.walkTopDown()
                .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
                .toList()
        if (apks.isEmpty()) {
            destDir.deleteRecursively()
            return
        }

        // Group per directory: one base + its splits per directory group.
        apks.groupBy { it.parentFile }.forEach { (dir, dirApks) ->
            val splitInfo = dirApks.map { it to isSplitArchive(context, it) }
            val bases = splitInfo.filter { !it.second }.map { it.first }
            val splits = splitInfo.filter { it.second }.map { it.first }
            when {
                bases.isEmpty() -> dirApks.forEach { out += ApkSet(it, containerName = container) }
                bases.size == 1 -> out += ApkSet(bases.first(), splits, container)
                else -> {
                    // Multiple independent APKs: attach splits to a conventional "base.apk"
                    // when present, otherwise emit every APK as its own set.
                    val conventional = bases.firstOrNull { it.name.equals("base.apk", ignoreCase = true) }
                    if (conventional != null) {
                        out += ApkSet(conventional, (bases - conventional) + splits, container)
                    } else {
                        dirApks.forEach { out += ApkSet(it, containerName = container) }
                    }
                }
            }
        }
    }

    /** True when the archive itself is a split, following XAPK/APKS naming conventions. */
    private fun isSplitArchive(
        context: Context,
        file: File,
    ): Boolean {
        val name = file.name.lowercase()
        if (name.startsWith("config.") || name.contains(".split_")) return true
        // Splits usually fail to parse as standalone packages while the base does not.
        return runCatching {
            context.packageManager.getPackageArchiveInfo(file.absolutePath, 0) == null
        }.getOrDefault(false)
    }

    /** Defensively unzips an archive into [destDir], rejecting zip-slip entries. */
    private fun unzip(
        archive: File,
        destDir: File,
    ): Boolean =
        try {
            destDir.mkdirs()
            ZipFile(archive).use { zip ->
                val destCanonical = destDir.canonicalPath + File.separator
                zip.entries().asSequence().forEach { entry ->
                    val target = File(destDir, entry.name)
                    if (!target.canonicalPath.startsWith(destCanonical)) return@forEach
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            target.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to unzip ${archive.name}", e)
            false
        }
}
