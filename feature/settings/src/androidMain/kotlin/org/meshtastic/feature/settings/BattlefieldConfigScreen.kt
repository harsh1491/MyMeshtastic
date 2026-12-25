package org.meshtastic.feature.settings

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import org.koin.compose.koinInject
import org.meshtastic.core.prefs.BattlefieldPrefs
import org.meshtastic.core.ui.component.MainAppBar

import org.meshtastic.core.ui.util.AccessControlState
import org.meshtastic.core.ui.util.LocalAccessPermissions

private data class UnitInfo(val code: String, val displayName: String, val drawableName: String)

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
    val canEdit = LocalAccessPermissions.current.canEditBattlefieldConfig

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
                readOnly = !canEdit,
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
                readOnly = !canEdit,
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
                        enabled = canEdit,
                        onClick = { draftUnitTypeCode = unit.code },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (canEdit) {
                Button(
                    onClick = {
                        if (!AccessControlState.permissions.canEditBattlefieldConfig) return@Button
                        focusManager.clearFocus()
                        prefs.setOperationId(draftOperationId)
                        prefs.setMissionId(draftMissionId)
                        prefs.setUnitTypeCode(draftUnitTypeCode)
                        onNavigateUp()
                    },
                    shape = RoundedCornerShape(3.dp),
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
            } else {
                Text(
                    text = "Read-only in View mode",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun UnitCard(
    unit: UnitInfo,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val bitmap = remember(unit.drawableName) {
        try {
            val resId = context.resources.getIdentifier(unit.drawableName, "drawable", context.packageName)
            if (resId != 0) {
                val original = BitmapFactory.decodeResource(context.resources, resId)
                if (original != null) Bitmap.createScaledBitmap(original, 120, 120, true) else null
            } else null
        } catch (_: Exception) {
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
            .clickable(enabled = enabled) { onClick() }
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