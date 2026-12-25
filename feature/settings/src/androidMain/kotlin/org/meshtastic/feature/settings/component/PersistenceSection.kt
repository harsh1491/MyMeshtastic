/*
 * Copyright (c) 2026 Meshtastic LLC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.meshtastic.feature.settings.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.database.DatabaseConstants
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.app_settings
import org.meshtastic.core.resources.device_db_cache_limit
import org.meshtastic.core.resources.device_db_cache_limit_summary
import org.meshtastic.core.ui.component.DropDownPreference
import org.meshtastic.core.ui.theme.AppTheme
import org.meshtastic.core.ui.util.AccessControlState
import org.meshtastic.core.ui.util.LocalAccessPermissions

/** Section for settings related to data persistence. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun PersistenceSection(
    cacheLimit: Int,
    onSetCacheLimit: (Int) -> Unit,
    nodeShortName: String,
    onExportData: (android.net.Uri) -> Unit,
) {
    val canEdit = LocalAccessPermissions.current.canEditSettings

    ExpressiveSection(title = stringResource(Res.string.app_settings)) {
        val cacheItems = remember {
            (DatabaseConstants.MIN_CACHE_LIMIT..DatabaseConstants.MAX_CACHE_LIMIT).map { it.toLong() to it.toString() }
        }
        DropDownPreference(
            title = stringResource(Res.string.device_db_cache_limit),
            enabled = canEdit,
            items = cacheItems,
            selectedItem = cacheLimit.toLong(),
            onItemSelected = { selected ->
                if (AccessControlState.permissions.canEditSettings) {
                    onSetCacheLimit(selected.toInt())
                }
            },
            summary = stringResource(Res.string.device_db_cache_limit_summary),
        )
    }
}

@Preview(showBackground = true)
@Composable
fun PersistenceSectionPreview() {
    AppTheme { PersistenceSection(cacheLimit = 100, onSetCacheLimit = {}, nodeShortName = "TEST", onExportData = {}) }
}