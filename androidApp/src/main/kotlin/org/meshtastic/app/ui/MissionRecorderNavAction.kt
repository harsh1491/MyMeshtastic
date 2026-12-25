package org.meshtastic.app.ui

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.runtime.LaunchedEffect
import org.meshtastic.core.ui.util.AccessControlState
import org.meshtastic.core.ui.util.LocalAccessPermissions

internal data class MissionDbOption(
    val fileName: String,
    val source: String, // "STAGING" or "DOWNLOADS"
    val uri: String,
    val sizeBytes: Long,
    val lastModified: Long,
)

class MissionRecorderController internal constructor(
    private val appContext: Context,
    private val recorderPrefs: SharedPreferences,
) {
    var isRecording by mutableStateOf(recorderPrefs.getBoolean("is_recording", false))
        internal set
    var recordedCount by mutableIntStateOf(recorderPrefs.getInt("recorded_count", 0))
        internal set
    var activeFileName by mutableStateOf(recorderPrefs.getString("active_file_name", "").orEmpty())
        internal set

    private var lastSeenSaveSeq by mutableLongStateOf(recorderPrefs.getLong("save_seq", 0L))
    private var lastSeenErrorSeq by mutableLongStateOf(recorderPrefs.getLong("error_seq", 0L))

    var showStartOptionsDialog by mutableStateOf(false)
        internal set
    var showCreateDialog by mutableStateOf(false)
        internal set
    var showSelectDialog by mutableStateOf(false)
        internal set

    var newDbName by mutableStateOf("")
        internal set
    var createNameError by mutableStateOf<String?>(null)
        internal set

    var isLoadingList by mutableStateOf(false)
        internal set
    internal var availableMissions by mutableStateOf<List<MissionDbOption>>(emptyList())
    internal var selectedMission by mutableStateOf<MissionDbOption?>(null)

    fun syncFromPrefs() {
        isRecording = recorderPrefs.getBoolean("is_recording", false)
        recordedCount = recorderPrefs.getInt("recorded_count", 0)
        activeFileName = recorderPrefs.getString("active_file_name", "").orEmpty()
    }

    fun onPrefChanged(sp: SharedPreferences, key: String?) {
        when (key) {
            "is_recording" -> isRecording = sp.getBoolean("is_recording", false)
            "recorded_count" -> recordedCount = sp.getInt("recorded_count", 0)
            "active_file_name" -> activeFileName = sp.getString("active_file_name", "").orEmpty()
            "list_updated_ts" -> {
                val rawJson = sp.getString("available_missions_json", "[]").orEmpty()
                availableMissions = parseMissionDbOptions(rawJson)
                isLoadingList = false
                if (selectedMission != null && availableMissions.none {
                        it.fileName == selectedMission?.fileName && it.source == selectedMission?.source
                    }
                ) {
                    selectedMission = null
                }
            }

            "save_seq" -> {
                val seq = sp.getLong("save_seq", 0L)
                if (seq > lastSeenSaveSeq) {
                    lastSeenSaveSeq = seq
                    val saved = sp.getString("last_saved_location", "").orEmpty()
                    if (saved.isNotBlank()) {
                        Toast.makeText(appContext, "Mission saved: $saved", Toast.LENGTH_LONG).show()
                    }
                }
            }

            "error_seq" -> {
                val seq = sp.getLong("error_seq", 0L)
                if (seq > lastSeenErrorSeq) {
                    lastSeenErrorSeq = seq
                    val err = sp.getString("error_msg", "").orEmpty()
                    isLoadingList = false
                    if (err.isNotBlank()) {
                        Toast.makeText(appContext, err, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    fun onActionClick() {
        if (!isRecording) {
            showStartOptionsDialog = true
        } else {
            sendRecorderCommand(action = "STOP")
        }
    }

    fun sendRecorderCommand(
        action: String,
        dbName: String = "",
        source: String = "",
        uri: String = "",
    ) {

        if (action != "STOP" && !AccessControlState.permissions.canRecordMission) {
            Toast.makeText(appContext, "View-only mode: recording disabled.", Toast.LENGTH_SHORT).show()
            return
        }


        runCatching {
            val nextSeq = maxOf(System.currentTimeMillis(), recorderPrefs.getLong("cmd_seq", 0L) + 1L)
            recorderPrefs.edit()
                .putString("cmd_action", action)
                .putString("cmd_db_name", dbName)
                .putString("cmd_source", source)
                .putString("cmd_uri", uri)
                .putLong("cmd_seq", nextSeq)
                .apply()
        }.onFailure { e ->
            Toast.makeText(appContext, "Recorder error: ${e.message ?: "unknown"}", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun rememberMissionRecorderController(): MissionRecorderController {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val recorderPrefs = remember(appContext) {
        appContext.getSharedPreferences("mission_recorder", Context.MODE_PRIVATE)
    }
    val controller = remember(recorderPrefs) {
        MissionRecorderController(appContext, recorderPrefs)
    }

    DisposableEffect(recorderPrefs, controller) {
        var disposed = false
        controller.syncFromPrefs()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            mainHandler.post {
                if (!disposed) controller.onPrefChanged(sp, key)
            }
        }
        recorderPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            disposed = true
            recorderPrefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    return controller
}

/**
 * Renders only the bottom-bar button. Dialogs live in [MissionRecorderDialogs] outside the bottom bar
 * so opening the soft keyboard never unmounts them.
 */
@Composable
fun MissionRecorderNavAction(
    isCompactDock: Boolean,
    controller: MissionRecorderController,
) {
    val colorScheme = MaterialTheme.colorScheme

    val permissions = LocalAccessPermissions.current
    if (!permissions.canRecordMission) {
        val badgeColor = colorScheme.onSurfaceVariant
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .border(BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f)), RoundedCornerShape(2.dp))
                    .padding(horizontal = if (isCompactDock) 8.dp else 4.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isCompactDock) "VIEW ONLY" else "VIEW",
                    color = badgeColor,
                    fontSize = if (isCompactDock) 10.sp else 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }


    val isRecording = controller.isRecording
    val recordedCount = controller.recordedCount

    val accentColor = if (isRecording) colorScheme.error else colorScheme.primary
    val bgColor = if (isRecording) colorScheme.error.copy(alpha = 0.16f) else colorScheme.primary.copy(alpha = 0.12f)

    if (isCompactDock) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .clickable(role = Role.Button, onClick = controller::onActionClick),
        ) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(if (isRecording) 3.dp else 2.dp)
                        .background(accentColor),
            )
            val label =
                when {
                    isRecording && maxWidth >= 116.dp -> "STOP ($recordedCount)"
                    isRecording -> "STOP"
                    maxWidth >= 124.dp -> "START MISSION"
                    else -> "START"
                }

            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(9.dp)
                            .clip(if (isRecording) RoundedCornerShape(1.dp) else CircleShape)
                            .background(accentColor),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    color = accentColor,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .clickable(role = Role.Button, onClick = controller::onActionClick),
        ) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(accentColor),
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(22.dp)
                            .border(
                                width = 1.5.dp,
                                color = accentColor,
                                shape = if (isRecording) RoundedCornerShape(3.dp) else CircleShape,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(9.dp)
                                .clip(if (isRecording) RoundedCornerShape(1.dp) else CircleShape)
                                .background(accentColor),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isRecording) "STOP" else "START",
                    color = accentColor,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Call once from MainScreen() outside MeshtasticNavigationSuite so IME visibility changes
 * do not dispose the open AlertDialog or lose text input.
 */
@Composable
fun MissionRecorderDialogs(controller: MissionRecorderController) {
    val colorScheme = MaterialTheme.colorScheme

    val permissions = LocalAccessPermissions.current
    LaunchedEffect(permissions.canRecordMission) {
        if (!permissions.canRecordMission) {
            controller.showStartOptionsDialog = false
            controller.showCreateDialog = false
            controller.showSelectDialog = false
            controller.isLoadingList = false
        }
    }
    if (!permissions.canRecordMission) return

    // ── Dialog 1: Choose Create vs Select Mission ──
    if (controller.showStartOptionsDialog) {
        AlertDialog(
            onDismissRequest = { controller.showStartOptionsDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(4.dp),
            title = {
                Text(
                    text = "START MISSION",
                    color = colorScheme.primary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Start a fresh database file or continue recording into an existing .db file.",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                    Button(
                        onClick = {
                            controller.showStartOptionsDialog = false
                            controller.newDbName = ""
                            controller.createNameError = null
                            controller.showCreateDialog = true
                        },
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                    ) {
                        Text(
                            text = "CREATE MISSION",
                            color = colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            controller.showStartOptionsDialog = false
                            controller.selectedMission = null
                            controller.isLoadingList = true
                            controller.showSelectDialog = true
                            controller.sendRecorderCommand(action = "REFRESH_LIST")
                        },
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, colorScheme.primary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
                    ) {
                        Text(
                            text = "SELECT MISSION",
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { controller.showStartOptionsDialog = false }) {
                    Text("CANCEL", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    // ── Dialog 2: Create Mission (Database Name Only) ──
    if (controller.showCreateDialog) {
        val previewFileName = sanitizePreviewDbName(controller.newDbName)
        AlertDialog(
            onDismissRequest = { controller.showCreateDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(4.dp),
            title = {
                Text(
                    text = "CREATE MISSION",
                    color = colorScheme.primary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a name for the database file (this will not change your Mission ID).",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                    OutlinedTextField(
                        value = controller.newDbName,
                        onValueChange = {
                            controller.newDbName = it
                            controller.createNameError = null
                        },
                        label = { Text("Database Name", color = colorScheme.onSurfaceVariant) },
                        placeholder = {
                            Text(
                                "e.g. Alpha_Patrol",
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            )
                        },
                        singleLine = true,
                        isError = controller.createNameError != null,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colorScheme.primary,
                            unfocusedBorderColor = colorScheme.outline,
                            focusedTextColor = colorScheme.onSurface,
                            unfocusedTextColor = colorScheme.onSurface,
                            cursorColor = colorScheme.primary,
                            focusedLabelColor = colorScheme.primary,
                            unfocusedLabelColor = colorScheme.onSurfaceVariant,
                        ),
                    )
                    if (controller.createNameError != null) {
                        Text(
                            text = controller.createNameError.orEmpty(),
                            color = colorScheme.error,
                            fontSize = 11.sp,
                        )
                    } else if (previewFileName.isNotEmpty()) {
                        Text(
                            text = "File: $previewFileName",
                            color = colorScheme.onSurface,
                            fontSize = 11.sp,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (previewFileName.isEmpty()) {
                            controller.createNameError = "Enter a valid name using letters, numbers, - or _."
                            return@Button
                        }
                        controller.sendRecorderCommand(action = "CREATE", dbName = controller.newDbName)
                        controller.showCreateDialog = false
                    },
                    shape = RoundedCornerShape(3.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                ) {
                    Text("START", color = colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.showCreateDialog = false }) {
                    Text("CANCEL", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    // ── Dialog 3: Select Existing .db File to Continue Recording ──
    if (controller.showSelectDialog) {
        AlertDialog(
            onDismissRequest = {
                controller.showSelectDialog = false
                controller.isLoadingList = false
            },
            containerColor = colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(4.dp),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "SELECT MISSION DB",
                        color = colorScheme.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    )
                    TextButton(
                        onClick = {
                            controller.isLoadingList = true
                            controller.sendRecorderCommand(action = "REFRESH_LIST")
                        },
                    ) {
                        Text("REFRESH", color = colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            },
            text = {
                when {
                    controller.isLoadingList -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colorScheme.primary, modifier = Modifier.size(32.dp))
                        }
                    }

                    controller.availableMissions.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No .db mission files found yet.",
                                color = colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(
                                items = controller.availableMissions,
                                key = { "${it.source}:${it.fileName}:${it.uri}" },
                            ) { item ->
                                val isSelected = controller.selectedMission?.fileName == item.fileName &&
                                        controller.selectedMission?.source == item.source &&
                                        controller.selectedMission?.uri == item.uri
                                val isUnsaved = item.source == "STAGING"
                                val badgeColor = if (isUnsaved) colorScheme.tertiary else colorScheme.primary

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            if (isSelected) colorScheme.primary.copy(alpha = 0.14f)
                                            else colorScheme.background,
                                        )
                                        .border(
                                            BorderStroke(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) colorScheme.primary else colorScheme.outlineVariant,
                                            ),
                                            shape = RoundedCornerShape(4.dp),
                                        )
                                        .clickable { controller.selectedMission = item }
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.fileName,
                                            color = colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isUnsaved) "UNSAVED" else "SAVED",
                                            color = badgeColor,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .border(BorderStroke(1.dp, badgeColor), RoundedCornerShape(2.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        text = "${formatModifiedDate(item.lastModified)}  •  ${formatFileSize(item.sizeBytes)}",
                                        color = colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosen = controller.selectedMission ?: return@Button
                        controller.sendRecorderCommand(
                            action = "RESUME",
                            dbName = chosen.fileName,
                            source = chosen.source,
                            uri = chosen.uri,
                        )
                        controller.showSelectDialog = false
                    },
                    enabled = controller.selectedMission != null && !controller.isLoadingList,
                    shape = RoundedCornerShape(3.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                ) {
                    Text("START", color = colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        controller.showSelectDialog = false
                        controller.isLoadingList = false
                    },
                ) {
                    Text("CANCEL", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

private fun parseMissionDbOptions(jsonStr: String): List<MissionDbOption> {
    return runCatching {
        val arr = JSONArray(jsonStr)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fileName = obj.optString("fileName")
                if (fileName.isBlank()) continue
                add(
                    MissionDbOption(
                        fileName = fileName,
                        source = obj.optString("source", "STAGING"),
                        uri = obj.optString("uri", ""),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        lastModified = obj.optLong("lastModified", 0L),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

private fun sanitizePreviewDbName(raw: String): String {
    val stripped = raw.trim().replace(Regex("\\.db$", RegexOption.IGNORE_CASE), "").trim()
    val cleaned = stripped
        .replace(Regex("[^A-Za-z0-9_\\- ]"), "_")
        .replace(Regex("\\s+"), "_")
        .replace(Regex("_+"), "_")
        .trim('_')
    return if (cleaned.isBlank()) "" else "$cleaned.db"
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    return String.format(Locale.US, "%.2f MB", kb / 1024.0)
}

private fun formatModifiedDate(ms: Long): String {
    if (ms <= 0L) return "Unknown time"
    return runCatching {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))
    }.getOrDefault("Unknown time")
}