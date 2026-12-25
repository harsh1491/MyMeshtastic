package org.meshtastic.feature.settings.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.analytics_okay
import org.meshtastic.core.resources.app_settings
import org.meshtastic.core.resources.location_disabled
import org.meshtastic.core.resources.provide_location_to_mesh
import org.meshtastic.core.ui.component.SwitchListItem
import org.meshtastic.core.ui.icon.BugReport
import org.meshtastic.core.ui.icon.LocationOn
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.util.isGpsDisabled
import org.meshtastic.core.ui.util.isLocationPermissionGranted
import org.meshtastic.core.ui.util.rememberRequestLocationPermission
import org.meshtastic.core.ui.util.rememberShowToastResource
import org.meshtastic.feature.settings.IS_STAN_CONFIG

/** Section managing privacy settings like analytics and location sharing. */
@Composable
fun PrivacySection(
    analyticsAvailable: Boolean,
    analyticsEnabled: Boolean,
    onToggleAnalytics: () -> Unit,
    provideLocation: Boolean,
    onToggleLocation: (Boolean) -> Unit,
    homoglyphEnabled: Boolean,
    onToggleHomoglyph: () -> Unit,
    startProvideLocation: () -> Unit,
    stopProvideLocation: () -> Unit,
) {
    val showToast = rememberShowToastResource()
    val isLocationGranted = isLocationPermissionGranted()
    val isGpsOff = isGpsDisabled()
    val requestLocationPermission =
        rememberRequestLocationPermission(onGranted = { startProvideLocation() }, onDenied = {})

    LaunchedEffect(provideLocation, isLocationGranted, isGpsOff) {
        if (provideLocation) {
            if (isLocationGranted) {
                if (!isGpsOff) {
                    startProvideLocation()
                } else {
                    showToast(Res.string.location_disabled)
                }
            } else {
                requestLocationPermission()
            }
        } else {
            stopProvideLocation()
        }
    }

    ExpressiveSection(title = stringResource(Res.string.app_settings)) {
        // Hidden in STAN: Allow analytics and crash reporting
        if (IS_STAN_CONFIG && analyticsAvailable) {
            SwitchListItem(
                text = stringResource(Res.string.analytics_okay),
                checked = analyticsEnabled,
                leadingIcon = MeshtasticIcons.BugReport,
                onClick = onToggleAnalytics,
            )
        }

        // Always visible in both STAN and STAN config
        SwitchListItem(
            text = stringResource(Res.string.provide_location_to_mesh),
            leadingIcon = MeshtasticIcons.LocationOn,
            enabled = !isGpsOff,
            checked = provideLocation,
            onClick = { onToggleLocation(!provideLocation) },
        )

//        // Hidden in STAN: Compact encoding for Cyrillic
//        if (IS_STAN_CONFIG) {
//            HomoglyphSetting(homoglyphEncodingEnabled = homoglyphEnabled, onToggle = onToggleHomoglyph)
//        }
    }
}