package org.meshtastic.app.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import java.io.File

enum class OfflineMapSource(val label: String) {
    AUTO("Both (Auto)"),
    FOLDER("Folder"),
    PACKAGE("Package"),
}

data class OfflineMapLookupResult(
    val file: File?,
    val originLabel: String?,
    val hadInvalidFile: Boolean,
    val blockedByPermission: Boolean,
)

private data class MapCandidate(
    val file: File,
    val originLabel: String,
    val isPublicFolder: Boolean,
)

fun hasAllFilesAccess(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
    } else {
        true
    }
}

fun openAllFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val launchedAppScreen = runCatching {
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess

    if (!launchedAppScreen) {
        runCatching {
            val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallback)
        }
    }
}

fun isValidMbTiles(file: File?): Boolean {
    if (file == null) return false
    return try {
        if (!file.exists() || !file.isFile || !file.canRead() || file.length() < 100L) {
            return false
        }
        file.inputStream().use { stream ->
            val header = ByteArray(16)
            val bytesRead = stream.read(header)
            bytesRead == 16 && String(header, Charsets.US_ASCII).startsWith("SQLite format 3")
        }
    } catch (_: Exception) {
        false
    }
}

/**
 * Resolves offline .mbtiles files from normal File Manager folders and/or the app package folder.
 * - Normal folders: offline_maps/, Download/STAN_Maps/, Download/
 * - Package folder: Android/data/<package>/files/
 * - AUTO checks normal folders first, then falls back to the package folder.
 */
fun resolveOfflineMapFile(
    context: Context,
    fileName: String,
    source: OfflineMapSource = OfflineMapSource.AUTO,
): OfflineMapLookupResult {
    val candidates = mutableListOf<MapCandidate>()

    if (source == OfflineMapSource.AUTO || source == OfflineMapSource.FOLDER) {
        runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let { extRoot ->
            candidates.add(MapCandidate(File(extRoot, "offline_maps/$fileName"), "Folder: offline_maps", true))
            candidates.add(MapCandidate(File(extRoot, "Download/STAN_Maps/$fileName"), "Folder: Download/STAN_Maps", true))
            candidates.add(MapCandidate(File(extRoot, "Download/$fileName"), "Folder: Download", true))
        }
    }

    if (source == OfflineMapSource.AUTO || source == OfflineMapSource.PACKAGE) {
        runCatching { context.getExternalFilesDir(null) }.getOrNull()?.let { pkgDir ->
            candidates.add(MapCandidate(File(pkgDir, fileName), "Package folder", false))
        }
    }

    val allFilesGranted = hasAllFilesAccess()
    var hadInvalidFile = false
    var checkedPublicFolder = false

    for (candidate in candidates) {
        if (candidate.isPublicFolder) checkedPublicFolder = true

        val existsAndReadable = runCatching {
            candidate.file.exists() && candidate.file.isFile && candidate.file.canRead()
        }.getOrDefault(false)

        if (!existsAndReadable) continue

        if (isValidMbTiles(candidate.file)) {
            return OfflineMapLookupResult(
                file = candidate.file,
                originLabel = candidate.originLabel,
                hadInvalidFile = hadInvalidFile,
                blockedByPermission = false,
            )
        } else {
            hadInvalidFile = true
        }
    }

    return OfflineMapLookupResult(
        file = null,
        originLabel = null,
        hadInvalidFile = hadInvalidFile,
        blockedByPermission = checkedPublicFolder && !allFilesGranted,
    )
}