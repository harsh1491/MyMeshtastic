package org.meshtastic.feature.settings

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.json.JSONArray
import org.koin.compose.koinInject
import org.meshtastic.core.prefs.BattlefieldPrefs
import org.meshtastic.core.ui.component.MainAppBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Simple local data class — no dependency on androidApp
private data class UnitInfo(val code: String, val displayName: String, val drawableName: String)

private data class MissionDbOption(
    val fileName: String,
    val source: String, // "STAGING" or "DOWNLOADS"
    val uri: String,
    val sizeBytes: Long,
    val lastModified: Long,
)

private val unitTypes = listOf(
    UnitInfo("S", "Soldier", "soldier_marker"),
    UnitInfo("T", "Tank", "marker_tank"),
    UnitInfo("D", "Drone", "marker_drone"),
    UnitInfo("H", "Heli", "marker_heli"),
)

@Composable
fun BattlefieldConfigScreen(onNavigateUp: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val prefs: BattlefieldPrefs = koinInject()
    val currentOperationId by prefs.operationId.collectAsStateWithLifecycle()
    val currentMissionId by prefs.missionId.collectAsStateWithLifecycle()
    val currentUnitTypeCode by prefs.unitTypeCode.collectAsStateWithLifecycle()

    var draftOperationId by rememberSaveable(currentOperationId) { mutableStateOf(currentOperationId) }
    var draftMissionId by rememberSaveable(currentMissionId) { mutableStateOf(currentMissionId) }
    var draftUnitTypeCode by rememberSaveable(currentUnitTypeCode) { mutableStateOf(currentUnitTypeCode) }

    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val recorderPrefs = remember {
        context.getSharedPreferences("mission_recorder", Context.MODE_PRIVATE)
    }

    var isRecording by remember {
        mutableStateOf(recorderPrefs.getBoolean("is_recording", false))
    }
    var recordedCount by remember {
        mutableIntStateOf(recorderPrefs.getInt("recorded_count", 0))
    }
    var activeFileName by remember {
        mutableStateOf(recorderPrefs.getString("active_file_name", "").orEmpty())
    }
    var lastSavedLocation by remember {
        mutableStateOf(recorderPrefs.getString("last_saved_location", "").orEmpty())
    }
    var lastSeenSaveSeq by remember {
        mutableLongStateOf(recorderPrefs.getLong("save_seq", 0L))
    }
    var lastSeenErrorSeq by remember {
        mutableLongStateOf(recorderPrefs.getLong("error_seq", 0L))
    }

    var showStartOptionsDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showSelectDialog by remember { mutableStateOf(false) }

    var newDbName by remember { mutableStateOf("") }
    var createNameError by remember { mutableStateOf<String?>(null) }

    var isLoadingList by remember { mutableStateOf(false) }
    var availableMissions by remember { mutableStateOf<List<MissionDbOption>>(emptyList()) }
    var selectedMission by remember { mutableStateOf<MissionDbOption?>(null) }

    fun sendRecorderCommand(
        action: String,
        dbName: String = "",
        source: String = "",
        uri: String = "",
    ) {
        val nextSeq = maxOf(System.currentTimeMillis(), recorderPrefs.getLong("cmd_seq", 0L) + 1L)
        recorderPrefs.edit()
            .putString("cmd_action", action)
            .putString("cmd_db_name", dbName)
            .putString("cmd_source", source)
            .putString("cmd_uri", uri)
            .putLong("cmd_seq", nextSeq)
            .apply()
    }

    DisposableEffect(recorderPrefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            mainHandler.post {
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
                            lastSavedLocation = saved
                            if (saved.isNotBlank()) {
                                Toast.makeText(context, "Mission saved: $saved", Toast.LENGTH_LONG).show()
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
                                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        }
        recorderPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { recorderPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // ── Dialog 1: Choose Create vs Select Mission ──
    if (showStartOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showStartOptionsDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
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
                            showStartOptionsDialog = false
                            newDbName = ""
                            createNameError = null
                            showCreateDialog = true
                        },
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
                            showStartOptionsDialog = false
                            selectedMission = null
                            isLoadingList = true
                            showSelectDialog = true
                            sendRecorderCommand(action = "REFRESH_LIST")
                        },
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
                TextButton(onClick = { showStartOptionsDialog = false }) {
                    Text("CANCEL", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    // ── Dialog 2: Create Mission (Database Name Only) ──
    if (showCreateDialog) {
        val previewFileName = sanitizePreviewDbName(newDbName)
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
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
                        value = newDbName,
                        onValueChange = {
                            newDbName = it
                            createNameError = null
                        },
                        label = { Text("Database Name", color = colorScheme.onSurfaceVariant) },
                        placeholder = {
                            Text(
                                "e.g. Alpha_Patrol",
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            )
                        },
                        singleLine = true,
                        isError = createNameError != null,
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
                    if (createNameError != null) {
                        Text(
                            text = createNameError.orEmpty(),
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
                            createNameError = "Enter a valid name using letters, numbers, - or _."
                            return@Button
                        }
                        prefs.setOperationId(draftOperationId)
                        prefs.setMissionId(draftMissionId)
                        prefs.setUnitTypeCode(draftUnitTypeCode)

                        sendRecorderCommand(action = "CREATE", dbName = newDbName)
                        showCreateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                ) {
                    Text("START", color = colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("CANCEL", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    // ── Dialog 3: Select Existing .db File to Continue Recording ──
    if (showSelectDialog) {
        AlertDialog(
            onDismissRequest = { showSelectDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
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
                            isLoadingList = true
                            sendRecorderCommand(action = "REFRESH_LIST")
                        },
                    ) {
                        Text("REFRESH", color = colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            },
            text = {
                when {
                    isLoadingList -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colorScheme.primary, modifier = Modifier.size(32.dp))
                        }
                    }

                    availableMissions.isEmpty() -> {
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
                                items = availableMissions,
                                key = { "${it.source}:${it.fileName}:${it.uri}" },
                            ) { item ->
                                val isSelected = selectedMission?.fileName == item.fileName &&
                                        selectedMission?.source == item.source &&
                                        selectedMission?.uri == item.uri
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
                                        .clickable { selectedMission = item }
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
                        val chosen = selectedMission ?: return@Button
                        prefs.setOperationId(draftOperationId)
                        prefs.setMissionId(draftMissionId)
                        prefs.setUnitTypeCode(draftUnitTypeCode)

                        sendRecorderCommand(
                            action = "RESUME",
                            dbName = chosen.fileName,
                            source = chosen.source,
                            uri = chosen.uri,
                        )
                        showSelectDialog = false
                    },
                    enabled = selectedMission != null && !isLoadingList,
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                ) {
                    Text("START", color = colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSelectDialog = false }) {
                    Text("CANCEL", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    Scaffold(
        topBar = {
            MainAppBar(
                title = "Battlefield Config",
                ourNode = null,
                showNodeChip = false,
                canNavigateUp = true,
                onNavigateUp = onNavigateUp,
                actions = {},
                onClickChip = {},
            )
        },
        containerColor = colorScheme.background,
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "OPERATION IDENTITY",
                color = colorScheme.primary,
                fontSize = 11.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = draftOperationId,
                onValueChange = { draftOperationId = it },
                label = { Text("Operation ID", color = colorScheme.onSurfaceVariant) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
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

            OutlinedTextField(
                value = draftMissionId,
                onValueChange = { draftMissionId = it },
                label = { Text("Mission ID", color = colorScheme.onSurfaceVariant) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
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

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "UNIT TYPE",
                color = colorScheme.primary,
                fontSize = 11.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                unitTypes.forEach { unit ->
                    UnitCard(
                        unit = unit,
                        isSelected = draftUnitTypeCode == unit.code,
                        onClick = { draftUnitTypeCode = unit.code },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    focusManager.clearFocus()
                    prefs.setOperationId(draftOperationId)
                    prefs.setMissionId(draftMissionId)
                    prefs.setUnitTypeCode(draftUnitTypeCode)
                    onNavigateUp()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
            ) {
                Text(
                    text = "SAVE",
                    color = colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
            }

            // ── MISSION BLACKBOX RECORDER ──
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "MISSION RECORDING",
                color = colorScheme.primary,
                fontSize = 11.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Bold,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colorScheme.surfaceContainerLow, RoundedCornerShape(4.dp))
                    .border(BorderStroke(1.dp, colorScheme.outlineVariant), RoundedCornerShape(4.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isRecording) {
                    Text(
                        text = "● RECORDING IN PROGRESS ($recordedCount events)",
                        color = colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (activeFileName.isNotBlank()) {
                        Text(
                            text = "Database: $activeFileName",
                            color = colorScheme.onSurface,
                            fontSize = 11.sp,
                        )
                    }
                } else {
                    Text(
                        text = if (lastSavedLocation.isNotBlank()) {
                            "Last Saved File:\n$lastSavedLocation"
                        } else {
                            "Create a new .db file or select an existing mission file to continue recording."
                        },
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        if (!isRecording) {
                            showStartOptionsDialog = true
                        } else {
                            sendRecorderCommand(action = "STOP")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) colorScheme.error else colorScheme.primary,
                    ),
                ) {
                    Text(
                        text = if (isRecording) "STOP MISSION & SAVE .DB" else "START MISSION",
                        color = if (isRecording) colorScheme.onError else colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                    )
                }
            }
        }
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
    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))
}

@Composable
private fun UnitCard(unit: UnitInfo, isSelected: Boolean, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val bitmap = remember(unit.drawableName) {
        try {
            val resId = context.resources.getIdentifier(unit.drawableName, "drawable", context.packageName)
            if (resId != 0) {
                val original = BitmapFactory.decodeResource(context.resources, resId)
                if (original != null) Bitmap.createScaledBitmap(original, 120, 120, true) else null
            } else null
        } catch (e: Exception) {
            null
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(80.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (isSelected) colorScheme.primary.copy(alpha = 0.12f)
                else colorScheme.surfaceContainerLow,
            )
            .border(
                BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) colorScheme.primary else colorScheme.outlineVariant,
                ),
                shape = RoundedCornerShape(4.dp),
            )
            .clickable { onClick() }
            .padding(8.dp),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = unit.displayName,
                modifier = Modifier.size(64.dp),
            )
        } else {
            Text(unit.code, color = colorScheme.primary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = unit.displayName.uppercase(),
            color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            letterSpacing = 0.5.sp,
        )
    }
}