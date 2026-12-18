package org.meshtastic.app.gateway

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.koin.core.context.GlobalContext
import org.meshtastic.app.battlefield.BattlefieldViewModel
import org.meshtastic.core.prefs.BattlefieldPrefs
import org.meshtastic.core.repository.NodeRepository
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

object MissionRecorderManager {

    private const val TAG = "MissionRecorder"
    private const val EXPORT_SUBFOLDER = "STAN_Missions"

    const val PREFS_NAME = "mission_recorder"
    const val KEY_IS_RECORDING = "is_recording"
    const val KEY_RECORDED_COUNT = "recorded_count"
    const val KEY_ACTIVE_FILE = "active_file_name"
    const val KEY_LAST_SAVED = "last_saved_location"
    const val KEY_SAVE_SEQ = "save_seq"
    const val KEY_ERROR_MSG = "error_msg"
    const val KEY_ERROR_SEQ = "error_seq"

    // Command handshake keys (used by BattlefieldConfigScreen across modules)
    const val KEY_COMMAND = "cmd_action"
    const val KEY_COMMAND_SEQ = "cmd_seq"
    const val KEY_CMD_DB_NAME = "cmd_db_name"
    const val KEY_CMD_SOURCE = "cmd_source"
    const val KEY_CMD_URI = "cmd_uri"

    // Mission file list keys
    const val KEY_AVAILABLE_MISSIONS_JSON = "available_missions_json"
    const val KEY_LIST_UPDATED_TS = "list_updated_ts"

    const val SOURCE_STAGING = "STAGING"
    const val SOURCE_DOWNLOADS = "DOWNLOADS"

    private const val URI_MAP_PREFIX = "export_uri_"

    private val dbExecutor = Executors.newSingleThreadExecutor()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordedEventCount = MutableStateFlow(0)
    val recordedEventCount: StateFlow<Int> = _recordedEventCount.asStateFlow()

    private val _activeFileName = MutableStateFlow<String?>(null)
    val activeFileName: StateFlow<String?> = _activeFileName.asStateFlow()

    private val _lastSavedLocation = MutableStateFlow<String?>(null)
    val lastSavedLocation: StateFlow<String?> = _lastSavedLocation.asStateFlow()

    @Volatile
    private var database: SQLiteDatabase? = null

    @Volatile
    private var stagingDbFile: File? = null

    @Volatile
    private var activeExportUri: String? = null

    @Volatile
    private var appContextRef: Context? = null

    private var lastHandledSeq: Long = 0L
    private var currentOperationId: String = "OP_DEFAULT"
    private var currentMissionId: String = "MISSION_DEFAULT"

    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    private data class ResolvedNodeMetadata(
        val longName: String,
        val shortName: String,
        val deviceOrigin: String, // "HOST" (connected tablet radio) or "REMOTE" (other mesh node)
        val unitRole: String,
        val altitude: Double?,
        val batteryLevel: Int?,
        val snr: Float?,
        val rssi: Int?,
        val hopsAway: Int?,
        val hwModel: String?,
    )

    private data class DownloadDbEntry(
        val fileName: String,
        val uri: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
    )

    fun init(context: Context) {
        val appContext = context.applicationContext
        appContextRef = appContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Capture current seq so old commands are never replayed after process/activity restart
        lastHandledSeq = prefs.getLong(KEY_COMMAND_SEQ, 0L)

        if (!_isRecording.value && database == null) {
            prefs.edit()
                .putBoolean(KEY_IS_RECORDING, false)
                .putInt(KEY_RECORDED_COUNT, 0)
                .putString(KEY_ACTIVE_FILE, "")
                .apply()
        }

        _lastSavedLocation.value = prefs.getString(KEY_LAST_SAVED, null)?.takeIf { it.isNotBlank() }

        if (prefListener == null) {
            prefListener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPrefs, key ->
                if (key == KEY_COMMAND_SEQ) {
                    val seq = sharedPrefs.getLong(KEY_COMMAND_SEQ, 0L)
                    if (seq <= lastHandledSeq) return@OnSharedPreferenceChangeListener
                    lastHandledSeq = seq

                    val command = sharedPrefs.getString(KEY_COMMAND, "").orEmpty()
                    when (command) {
                        "CREATE" -> {
                            val dbName = sharedPrefs.getString(KEY_CMD_DB_NAME, "").orEmpty()
                            createAndStartMission(appContext, dbName)
                        }

                        "RESUME" -> {
                            val dbName = sharedPrefs.getString(KEY_CMD_DB_NAME, "").orEmpty()
                            val source = sharedPrefs.getString(KEY_CMD_SOURCE, SOURCE_STAGING).orEmpty()
                            val uriStr = sharedPrefs.getString(KEY_CMD_URI, "").orEmpty()
                            resumeMission(appContext, dbName, source, uriStr)
                        }

                        "STOP" -> stopMissionAndExport(appContext)

                        "REFRESH_LIST" -> refreshAvailableMissions(appContext)
                    }
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(prefListener)
        }
    }

    /**
     * Scans both interrupted/unsaved files (mission_staging) and saved files
     * (Downloads/STAN_Missions) and publishes the list to SharedPreferences.
     */
    fun refreshAvailableMissions(context: Context) {
        val appContext = context.applicationContext
        appContextRef = appContext

        dbExecutor.execute {
            try {
                val stagingDir = File(appContext.filesDir, "mission_staging").apply { mkdirs() }
                val jsonArray = JSONArray()
                val items = mutableListOf<JSONObject>()

                // 1. Interrupted / unsaved files sitting in internal staging
                stagingDir.listFiles { file ->
                    file.isFile && file.name.endsWith(".db", ignoreCase = true)
                }?.forEach { file ->
                    items.add(
                        JSONObject().apply {
                            put("fileName", file.name)
                            put("source", SOURCE_STAGING)
                            put("uri", "")
                            put("sizeBytes", file.length())
                            put("lastModified", file.lastModified())
                        }
                    )
                }

                // 2. Previously saved files in Downloads/STAN_Missions
                listDownloadsDatabases(appContext).forEach { entry ->
                    items.add(
                        JSONObject().apply {
                            put("fileName", entry.fileName)
                            put("source", SOURCE_DOWNLOADS)
                            put("uri", entry.uri)
                            put("sizeBytes", entry.sizeBytes)
                            put("lastModified", entry.lastModifiedMs)
                        }
                    )
                }

                // Sort newest first so the most recent / crashed mission appears right at the top
                items.sortByDescending { it.optLong("lastModified", 0L) }
                items.forEach { jsonArray.put(it) }

                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_AVAILABLE_MISSIONS_JSON, jsonArray.toString())
                    .putLong(KEY_LIST_UPDATED_TS, System.currentTimeMillis())
                    .apply()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to list mission databases: ${e.message}", e)
                publishError(appContext, "Could not load mission list: ${e.message}")
            }
        }
    }

    /**
     * Creates a brand-new SQLite database named strictly after `requestedDbName`.
     * Operation ID and Mission ID continue coming from BattlefieldPrefs independently.
     */
    fun createAndStartMission(context: Context, requestedDbName: String) {
        val appContext = context.applicationContext
        appContextRef = appContext

        val fileName = sanitizeDbFileName(requestedDbName)
        if (fileName.isBlank()) {
            publishError(appContext, "Please enter a valid database name.")
            return
        }

        dbExecutor.execute {
            if (_isRecording.value || database != null) {
                publishError(appContext, "A mission recording is already active.")
                return@execute
            }

            try {
                val stagingDir = File(appContext.filesDir, "mission_staging").apply { mkdirs() }
                val dbFile = File(stagingDir, fileName)

                val existsInStaging = dbFile.exists()
                val existsInDownloads = findExistingInDownloads(appContext, fileName) != null

                if (existsInStaging || existsInDownloads) {
                    publishError(
                        appContext,
                        "'$fileName' already exists. Choose a different name or use Select Mission to continue it."
                    )
                    return@execute
                }

                refreshCurrentIdsFromPrefs()

                val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
                configureCrashSafeJournal(db)
                ensureSchemaUpToDate(db)

                database = db
                stagingDbFile = dbFile
                activeExportUri = null
                _recordedEventCount.value = 0
                _activeFileName.value = fileName
                _isRecording.value = true

                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(URI_MAP_PREFIX + fileName)
                    .putBoolean(KEY_IS_RECORDING, true)
                    .putInt(KEY_RECORDED_COUNT, 0)
                    .putString(KEY_ACTIVE_FILE, fileName)
                    .apply()

                Log.i(TAG, "New mission DB created and recording started: $fileName")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create mission DB '$fileName': ${e.message}", e)
                _isRecording.value = false
                _activeFileName.value = null
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_IS_RECORDING, false)
                    .putString(KEY_ACTIVE_FILE, "")
                    .apply()
                publishError(appContext, "Failed to create database: ${e.message}")
            }
        }
    }

    /**
     * Opens an existing mission .db file (either an interrupted staging file or a saved
     * Downloads/STAN_Missions file) and appends all subsequent events into it.
     */
    fun resumeMission(
        context: Context,
        fileName: String,
        source: String,
        uriStr: String,
    ) {
        val appContext = context.applicationContext
        appContextRef = appContext

        if (fileName.isBlank()) {
            publishError(appContext, "No mission database selected.")
            return
        }

        dbExecutor.execute {
            if (_isRecording.value || database != null) {
                publishError(appContext, "A mission recording is already active.")
                return@execute
            }

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            try {
                val stagingDir = File(appContext.filesDir, "mission_staging").apply { mkdirs() }
                val targetFile = File(stagingDir, fileName)
                var resolvedExportUri: String? = null

                if (source == SOURCE_DOWNLOADS) {
                    val tempCopy = File(stagingDir, "$fileName.importing")
                    if (tempCopy.exists()) tempCopy.delete()

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val uri = if (uriStr.isNotBlank()) {
                            Uri.parse(uriStr)
                        } else {
                            findExistingInDownloads(appContext, fileName)?.let { Uri.parse(it.uri) }
                        } ?: throw IllegalStateException("Saved file '$fileName' not found in Downloads.")

                        appContext.contentResolver.openInputStream(uri)?.use { input ->
                            tempCopy.outputStream().use { output -> input.copyTo(output) }
                        } ?: throw IllegalStateException("Could not open '$fileName' for reading.")

                        resolvedExportUri = uri.toString()
                    } else {
                        @Suppress("DEPRECATION")
                        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        val savedFile = File(File(downloadsDir, EXPORT_SUBFOLDER), fileName)
                        if (!savedFile.exists()) {
                            throw IllegalStateException("Saved file '$fileName' not found.")
                        }
                        FileInputStream(savedFile).use { input ->
                            tempCopy.outputStream().use { output -> input.copyTo(output) }
                        }
                        resolvedExportUri = savedFile.absolutePath
                    }

                    // Remove stale sidecar files before replacing staging target with Downloads copy
                    File(stagingDir, "${targetFile.name}-wal").delete()
                    File(stagingDir, "${targetFile.name}-shm").delete()
                    File(stagingDir, "${targetFile.name}-journal").delete()
                    if (targetFile.exists()) targetFile.delete()
                    if (!tempCopy.renameTo(targetFile)) {
                        tempCopy.copyTo(targetFile, overwrite = true)
                        tempCopy.delete()
                    }

                    prefs.edit().putString(URI_MAP_PREFIX + fileName, resolvedExportUri).apply()
                } else {
                    // Resuming interrupted file right inside mission_staging (preserve journal/WAL!)
                    if (!targetFile.exists()) {
                        throw IllegalStateException("Unsaved file '$fileName' was not found.")
                    }
                    resolvedExportUri = prefs.getString(URI_MAP_PREFIX + fileName, null)?.takeIf { it.isNotBlank() }
                }

                refreshCurrentIdsFromPrefs()

                val db = SQLiteDatabase.openOrCreateDatabase(targetFile, null)
                configureCrashSafeJournal(db)
                ensureSchemaUpToDate(db)

                val existingCount = db.rawQuery("SELECT COUNT(*) FROM mission_logs", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }

                database = db
                stagingDbFile = targetFile
                activeExportUri = resolvedExportUri
                _recordedEventCount.value = existingCount
                _activeFileName.value = fileName
                _isRecording.value = true

                prefs.edit()
                    .putBoolean(KEY_IS_RECORDING, true)
                    .putInt(KEY_RECORDED_COUNT, existingCount)
                    .putString(KEY_ACTIVE_FILE, fileName)
                    .apply()

                Log.i(TAG, "Resumed mission DB '$fileName' from $source ($existingCount existing rows)")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to resume mission DB '$fileName': ${e.message}", e)
                _isRecording.value = false
                _activeFileName.value = null
                prefs.edit()
                    .putBoolean(KEY_IS_RECORDING, false)
                    .putString(KEY_ACTIVE_FILE, "")
                    .apply()
                publishError(appContext, "Could not resume '$fileName': ${e.message}")
            }
        }
    }

    /**
     * Kept for direct Kotlin callers; behaves like createAndStartMission using fallback name if needed.
     */
    fun startMission(
        context: Context,
        operationId: String? = null,
        missionId: String? = null,
    ) {
        val bfPrefs = runCatching { GlobalContext.get().getOrNull<BattlefieldPrefs>() }.getOrNull()
        val opPart = (operationId ?: bfPrefs?.operationId?.value).orEmpty().ifBlank { "OP_DEFAULT" }
        val missionPart = (missionId ?: bfPrefs?.missionId?.value).orEmpty().ifBlank { "MISSION_DEFAULT" }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        createAndStartMission(context, "STAN_${opPart}_${missionPart}_$ts")
    }

    fun logEvent(
        category: String,
        sourceId: String,
        destinationId: String = "BROADCAST",
        latitude: Double? = null,
        longitude: Double? = null,
        altitude: Double? = null,
        batteryLevel: Int? = null,
        snr: Float? = null,
        rssi: Int? = null,
        extraFields: Map<String, Any?> = emptyMap(),
        payload: String = "",
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        if (!_isRecording.value) return

        val bfPrefs = runCatching { GlobalContext.get().getOrNull<BattlefieldPrefs>() }.getOrNull()
        val opId = bfPrefs?.operationId?.value?.takeIf { it.isNotBlank() } ?: currentOperationId
        val missionId = bfPrefs?.missionId?.value?.takeIf { it.isNotBlank() } ?: currentMissionId
        val isoTimestamp = formatIsoTimestamp(timestampMs)

        val nodeMeta = resolveNodeMetadata(sourceId)
        val finalAltitude = altitude ?: nodeMeta.altitude
        val finalBattery = batteryLevel ?: nodeMeta.batteryLevel
        val finalSnr = snr ?: nodeMeta.snr
        val finalRssi = rssi ?: nodeMeta.rssi

        val telemetryJson = buildTelemetryJson(
            sourceId = sourceId,
            meta = nodeMeta,
            latitude = latitude,
            longitude = longitude,
            altitude = finalAltitude,
            batteryLevel = finalBattery,
            snr = finalSnr,
            rssi = finalRssi,
            extraFields = extraFields,
        )

        dbExecutor.execute {
            val db = database ?: return@execute
            if (!db.isOpen) return@execute

            try {
                val values = ContentValues().apply {
                    put("timestamp", isoTimestamp)
                    put("operation_id", opId)
                    put("mission_id", missionId)
                    put("category", category)
                    put("source_id", sourceId)
                    put("destination_id", destinationId)
                    if (latitude != null) put("latitude", latitude) else putNull("latitude")
                    if (longitude != null) put("longitude", longitude) else putNull("longitude")
                    put("payload", payload)
                    put("source_name", nodeMeta.longName)
                    put("device_origin", nodeMeta.deviceOrigin)
                    put("unit_role", nodeMeta.unitRole)
                    if (finalAltitude != null) put("altitude", finalAltitude) else putNull("altitude")
                    if (finalBattery != null) put("battery_level", finalBattery) else putNull("battery_level")
                    if (finalSnr != null) put("snr", finalSnr) else putNull("snr")
                    if (finalRssi != null) put("rssi", finalRssi) else putNull("rssi")
                    put("telemetry_json", telemetryJson)
                }

                val rowId = db.insert("mission_logs", null, values)
                if (rowId != -1L) {
                    val newCount = _recordedEventCount.value + 1
                    _recordedEventCount.value = newCount
                    appContextRef?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        ?.edit()
                        ?.putInt(KEY_RECORDED_COUNT, newCount)
                        ?.apply()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert mission log row: ${e.message}", e)
            }
        }
    }

    fun stopMissionAndExport(
        context: Context,
        onComplete: ((success: Boolean, displayPath: String) -> Unit)? = null,
    ) {
        val appContext = context.applicationContext
        appContextRef = appContext

        dbExecutor.execute {
            if (!_isRecording.value && database == null) {
                onComplete?.invoke(false, "No active mission recording")
                return@execute
            }

            _isRecording.value = false
            val db = database
            val sourceFile = stagingDbFile
            val previousExportUri = activeExportUri
            database = null
            stagingDbFile = null
            activeExportUri = null

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

            try {
                if (db != null && db.isOpen) {
                    runCatching {
                        db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                    }
                    db.close()
                }

                if (sourceFile == null || !sourceFile.exists()) {
                    _activeFileName.value = null
                    prefs.edit()
                        .putBoolean(KEY_IS_RECORDING, false)
                        .putString(KEY_ACTIVE_FILE, "")
                        .apply()
                    publishError(appContext, "Staging database file not found.")
                    onComplete?.invoke(false, "Staging database file not found")
                    return@execute
                }

                val savedPath = exportToDownloads(appContext, sourceFile, previousExportUri)
                _activeFileName.value = null
                _lastSavedLocation.value = savedPath

                prefs.edit()
                    .remove(URI_MAP_PREFIX + sourceFile.name)
                    .putBoolean(KEY_IS_RECORDING, false)
                    .putString(KEY_ACTIVE_FILE, "")
                    .putString(KEY_LAST_SAVED, savedPath)
                    .putLong(KEY_SAVE_SEQ, System.currentTimeMillis())
                    .apply()

                File(sourceFile.parentFile, "${sourceFile.name}-wal").delete()
                File(sourceFile.parentFile, "${sourceFile.name}-shm").delete()
                File(sourceFile.parentFile, "${sourceFile.name}-journal").delete()
                sourceFile.delete()

                Log.i(TAG, "Mission .db exported to File Manager: $savedPath")
                onComplete?.invoke(true, savedPath)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop/export mission database: ${e.message}", e)
                _activeFileName.value = null
                prefs.edit()
                    .putBoolean(KEY_IS_RECORDING, false)
                    .putString(KEY_ACTIVE_FILE, "")
                    .apply()
                publishError(appContext, "Export failed: ${e.message}")
                onComplete?.invoke(false, "Export failed: ${e.message}")
            }
        }
    }

    private fun configureCrashSafeJournal(db: SQLiteDatabase) {
        // Flush any old WAL data first in case this file was created with WAL mode
        runCatching {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        }
        // DELETE journal mode writes committed rows directly into the main .db file
        runCatching {
            db.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
        }
    }

    private fun ensureSchemaUpToDate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS mission_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp TEXT,
                operation_id TEXT,
                mission_id TEXT,
                category TEXT,
                source_id TEXT,
                destination_id TEXT,
                latitude REAL,
                longitude REAL,
                payload TEXT,
                source_name TEXT,
                device_origin TEXT,
                unit_role TEXT,
                altitude REAL,
                battery_level INTEGER,
                snr REAL,
                rssi INTEGER,
                telemetry_json TEXT
            )
            """.trimIndent()
        )

        val existingColumns = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info(mission_logs)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) {
                    existingColumns.add(cursor.getString(nameIdx).lowercase(Locale.US))
                }
            }
        }

        val requiredExtras = listOf(
            "source_name" to "TEXT",
            "device_origin" to "TEXT",
            "unit_role" to "TEXT",
            "altitude" to "REAL",
            "battery_level" to "INTEGER",
            "snr" to "REAL",
            "rssi" to "INTEGER",
            "telemetry_json" to "TEXT",
        )

        requiredExtras.forEach { (colName, colType) ->
            if (!existingColumns.contains(colName)) {
                db.execSQL("ALTER TABLE mission_logs ADD COLUMN $colName $colType")
            }
        }
    }

    private fun refreshCurrentIdsFromPrefs() {
        val bfPrefs = runCatching { GlobalContext.get().getOrNull<BattlefieldPrefs>() }.getOrNull()
        currentOperationId = bfPrefs?.operationId?.value?.takeIf { it.isNotBlank() } ?: "OP_DEFAULT"
        currentMissionId = bfPrefs?.missionId?.value?.takeIf { it.isNotBlank() } ?: "MISSION_DEFAULT"
    }

    private fun listDownloadsDatabases(context: Context): List<DownloadDbEntry> {
        val results = mutableListOf<DownloadDbEntry>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val expectedFolder = "${Environment.DIRECTORY_DOWNLOADS}/$EXPORT_SUBFOLDER"
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.RELATIVE_PATH,
            )
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
            val selectionArgs = arrayOf("$expectedFolder%")

            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val relCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)

                while (cursor.moveToNext()) {
                    val relPath = cursor.getString(relCol)?.trimEnd('/').orEmpty()
                    if (!relPath.equals(expectedFolder, ignoreCase = true)) continue

                    val displayName = cursor.getString(nameCol).orEmpty()
                    if (!displayName.endsWith(".db", ignoreCase = true)) continue

                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    results.add(
                        DownloadDbEntry(
                            fileName = displayName,
                            uri = uri.toString(),
                            sizeBytes = cursor.getLong(sizeCol),
                            lastModifiedMs = cursor.getLong(dateCol) * 1000L,
                        )
                    )
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val targetDir = File(downloadsDir, EXPORT_SUBFOLDER)
            targetDir.listFiles { file ->
                file.isFile && file.name.endsWith(".db", ignoreCase = true)
            }?.forEach { file ->
                results.add(
                    DownloadDbEntry(
                        fileName = file.name,
                        uri = file.absolutePath,
                        sizeBytes = file.length(),
                        lastModifiedMs = file.lastModified(),
                    )
                )
            }
        }

        return results
    }

    private fun findExistingInDownloads(context: Context, fileName: String): DownloadDbEntry? {
        return listDownloadsDatabases(context).firstOrNull {
            it.fileName.equals(fileName, ignoreCase = true)
        }
    }

    private fun exportToDownloads(
        context: Context,
        sourceFile: File,
        existingUriStr: String?,
    ): String {
        val fileName = sourceFile.name

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver

            // Try overwriting the original MediaStore entry in-place when resuming
            val candidateUri = existingUriStr
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: findExistingInDownloads(context, fileName)?.let { Uri.parse(it.uri) }

            if (candidateUri != null) {
                val overwritten = runCatching {
                    resolver.openOutputStream(candidateUri, "wt")?.use { outStream ->
                        FileInputStream(sourceFile).use { inStream -> inStream.copyTo(outStream) }
                    } != null
                }.getOrDefault(false)

                if (overwritten) {
                    return "Downloads/$EXPORT_SUBFOLDER/$fileName"
                }
                Log.w(TAG, "In-place overwrite unavailable for $candidateUri; creating recovered copy")
            }

            // Insert a fresh entry (use timestamp suffix only if a non-writable file already holds the name)
            val targetDisplayName = if (candidateUri != null) {
                val base = fileName.replace(Regex("\\.db$", RegexOption.IGNORE_CASE), "")
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                "${base}_updated_$ts.db"
            } else {
                fileName
            }

            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$EXPORT_SUBFOLDER"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, targetDisplayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/x-sqlite3")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore failed to create download entry")

            resolver.openOutputStream(uri)?.use { outStream ->
                FileInputStream(sourceFile).use { inStream -> inStream.copyTo(outStream) }
            } ?: throw IllegalStateException("Unable to open output stream for $uri")

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)

            val finalName = resolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: targetDisplayName

            return "Downloads/$EXPORT_SUBFOLDER/$finalName"
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val targetDir = File(downloadsDir, EXPORT_SUBFOLDER).apply { mkdirs() }
            val destFile = File(targetDir, fileName)

            FileInputStream(sourceFile).use { inStream ->
                destFile.outputStream().use { outStream -> inStream.copyTo(outStream) }
            }

            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), null, null)
            return destFile.absolutePath
        }
    }

    private fun resolveNodeMetadata(sourceId: String): ResolvedNodeMetadata {
        val nodeRepo = runCatching { GlobalContext.get().getOrNull<NodeRepository>() }.getOrNull()
        val battlefieldVm = runCatching { GlobalContext.get().getOrNull<BattlefieldViewModel>() }.getOrNull()

        val myHostId = nodeRepo?.myId?.value.orEmpty()
        val isHost = myHostId.isNotEmpty() && sourceId.equals(myHostId, ignoreCase = true)
        val deviceOrigin = if (isHost) "HOST" else "REMOTE"

        val unitRole = runCatching {
            battlefieldVm?.getUnitTypeForNode(sourceId)?.name
        }.getOrNull() ?: "SOLDIER"

        var longName = ""
        var shortName = ""
        var altitude: Double? = null
        var batteryLevel: Int? = null
        var snr: Float? = null
        var rssi: Int? = null
        var hopsAway: Int? = null
        var hwModel: String? = null

        if (nodeRepo != null) {
            runCatching {
                val nodeEntity = findNodeEntity(nodeRepo, sourceId)
                if (nodeEntity != null) {
                    val userObj = readProperty(nodeEntity, "user")
                    if (userObj != null) {
                        longName = (readProperty(userObj, "long_name") ?: readProperty(userObj, "longName"))
                            ?.toString().orEmpty()
                        shortName = (readProperty(userObj, "short_name") ?: readProperty(userObj, "shortName"))
                            ?.toString().orEmpty()
                        hwModel = (readProperty(userObj, "hw_model") ?: readProperty(userObj, "hwModel"))
                            ?.toString()
                    }

                    snr = (readProperty(nodeEntity, "snr") as? Number)?.toFloat()
                    rssi = (readProperty(nodeEntity, "rssi") as? Number)?.toInt()
                    hopsAway = ((readProperty(nodeEntity, "hopsAway") ?: readProperty(nodeEntity, "hops_away")) as? Number)?.toInt()

                    val posObj = readProperty(nodeEntity, "position")
                    if (posObj != null) {
                        val altNum = readProperty(posObj, "altitude") as? Number
                        if (altNum != null && altNum.toInt() != 0) {
                            altitude = altNum.toDouble()
                        }
                    }

                    val devTelemetry = readProperty(nodeEntity, "deviceTelemetry")
                        ?: readProperty(nodeEntity, "device_telemetry")
                    val devMetrics = if (devTelemetry != null) {
                        readProperty(devTelemetry, "device_metrics") ?: readProperty(devTelemetry, "deviceMetrics")
                    } else null

                    val batNum = ((readProperty(devMetrics ?: nodeEntity, "battery_level")
                        ?: readProperty(devMetrics ?: nodeEntity, "batteryLevel")) as? Number)?.toInt()
                    if (batNum != null && batNum > 0) {
                        batteryLevel = batNum
                    }
                }
            }
        }

        return ResolvedNodeMetadata(
            longName = longName.ifBlank { sourceId },
            shortName = shortName.ifBlank { sourceId.takeLast(4) },
            deviceOrigin = deviceOrigin,
            unitRole = unitRole,
            altitude = altitude,
            batteryLevel = batteryLevel,
            snr = snr,
            rssi = rssi,
            hopsAway = hopsAway,
            hwModel = hwModel,
        )
    }

    private fun findNodeEntity(nodeRepo: NodeRepository, sourceId: String): Any? {
        val mapRaw = readProperty(nodeRepo, "nodeDBbyNum")
        val nodesMap = when (mapRaw) {
            is StateFlow<*> -> mapRaw.value as? Map<*, *>
            is Map<*, *> -> mapRaw
            else -> null
        } ?: return null

        val numericId = sourceId.removePrefix("!").toLongOrNull(16)?.toInt()
        if (numericId != null && nodesMap.containsKey(numericId)) {
            return nodesMap[numericId]
        }

        return nodesMap.values.firstOrNull { entity ->
            val user = entity?.let { readProperty(it, "user") }
            val id = user?.let { readProperty(it, "id")?.toString() }
            id.equals(sourceId, ignoreCase = true)
        }
    }

    private fun readProperty(target: Any, name: String): Any? {
        return runCatching {
            val getterName = "get" + name.replaceFirstChar { it.uppercaseChar() }
            val method = target.javaClass.methods.firstOrNull {
                (it.name == getterName || it.name == name) && it.parameterCount == 0
            }
            if (method != null) {
                method.invoke(target)
            } else {
                val field = target.javaClass.declaredFields.firstOrNull { it.name == name }
                field?.apply { isAccessible = true }?.get(target)
            }
        }.getOrNull()
    }

    private fun buildTelemetryJson(
        sourceId: String,
        meta: ResolvedNodeMetadata,
        latitude: Double?,
        longitude: Double?,
        altitude: Double?,
        batteryLevel: Int?,
        snr: Float?,
        rssi: Int?,
        extraFields: Map<String, Any?>,
    ): String {
        return JSONObject().apply {
            put("source_id", sourceId)
            put("long_name", meta.longName)
            put("short_name", meta.shortName)
            put("device_origin", meta.deviceOrigin)
            put("unit_role", meta.unitRole)
            if (latitude != null) put("latitude", latitude)
            if (longitude != null) put("longitude", longitude)
            if (altitude != null) put("altitude_m", altitude)
            if (batteryLevel != null) put("battery_pct", batteryLevel)
            if (snr != null) put("snr_db", snr)
            if (rssi != null) put("rssi_dbm", rssi)
            if (meta.hopsAway != null) put("hops_away", meta.hopsAway)
            if (!meta.hwModel.isNullOrBlank()) put("hw_model", meta.hwModel)
            extraFields.forEach { (k, v) ->
                if (v != null) put(k, v)
            }
        }.toString()
    }

    private fun publishError(context: Context, message: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ERROR_MSG, message)
            .putLong(KEY_ERROR_SEQ, System.currentTimeMillis())
            .apply()
    }

    private fun formatIsoTimestamp(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(timestampMs))
    }

    private fun sanitizeDbFileName(raw: String): String {
        val stripped = raw.trim().replace(Regex("\\.db$", RegexOption.IGNORE_CASE), "").trim()
        val cleaned = stripped
            .replace(Regex("[^A-Za-z0-9_\\- ]"), "_")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return if (cleaned.isBlank()) "" else "$cleaned.db"
    }
}