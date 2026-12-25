package org.meshtastic.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.meshtastic.core.ui.util.AccessControlState
import org.meshtastic.core.ui.util.LocalAccessPermissions

object TacticalRadioSelectionState {
    var selectedGnss by mutableStateOf("GPS")
    var selectedModulation by mutableStateOf("4GFSK")
}

@Composable
fun TacticalRadioOptionsSection(modifier: Modifier = Modifier) {
    val canEdit = LocalAccessPermissions.current.canEditSettings
    val gnssOptions = listOf("GPS", "GLONASS", "NAVIC")
    val modulationOptions = listOf("4GFSK", "GMSK", "QPSK")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        // 1.1 GNSS Settings
        TacticalDropdownOption(
            title = "GNSS Settings",
            options = gnssOptions,
            selectedOption = TacticalRadioSelectionState.selectedGnss,
            enabled = canEdit,
            onOptionSelected = {
                if (AccessControlState.permissions.canEditSettings) {
                    TacticalRadioSelectionState.selectedGnss = it
                }
            },
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 1.2 Modulation
        TacticalDropdownOption(
            title = "Modulation",
            options = modulationOptions,
            selectedOption = TacticalRadioSelectionState.selectedModulation,
            enabled = canEdit,
            onOptionSelected = {
                if (AccessControlState.permissions.canEditSettings) {
                    TacticalRadioSelectionState.selectedModulation = it
                }
            },
        )
    }
}

@Composable
private fun TacticalDropdownOption(
    title: String,
    options: List<String>,
    selectedOption: String,
    enabled: Boolean = true,
    onOptionSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(enabled) {
        if (!enabled) expanded = false
    }

    val colorScheme = MaterialTheme.colorScheme
    val contentColor = if (enabled) colorScheme.onSurface else colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val borderColor = if (enabled) colorScheme.outline else colorScheme.outlineVariant.copy(alpha = 0.5f)
    val bgColor = if (enabled) {
        colorScheme.surfaceVariant.copy(alpha = 0.5f)
    } else {
        colorScheme.surfaceVariant.copy(alpha = 0.2f)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) {
                        if (AccessControlState.permissions.canEditSettings) {
                            expanded = true
                        }
                    },
                shape = RoundedCornerShape(8.dp),
                color = bgColor,
                border = BorderStroke(1.dp, borderColor),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedOption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor,
                        modifier = Modifier.weight(1f),
                    )
                    if (enabled) {
                        Text(
                            text = "▼",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = expanded && enabled,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(text = option) },
                        onClick = {
                            if (AccessControlState.permissions.canEditSettings) {
                                onOptionSelected(option)
                            }
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}