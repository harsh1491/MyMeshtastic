package org.meshtastic.feature.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eygraber.uri.toKmpUri
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.common.util.nowMillis
import org.meshtastic.core.common.util.toDate
import org.meshtastic.core.common.util.toInstant
import org.meshtastic.core.navigation.Route
import org.meshtastic.core.navigation.SettingsRoute
import org.meshtastic.core.navigation.WifiProvisionRoute
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.bottom_nav_settings
import org.meshtastic.core.resources.export_configuration
import org.meshtastic.core.resources.filter_settings
import org.meshtastic.core.resources.import_configuration
import org.meshtastic.core.resources.preferences_language
import org.meshtastic.core.resources.remotely_administrating
import org.meshtastic.core.resources.wifi_devices
import org.meshtastic.core.ui.component.ListItem
import org.meshtastic.core.ui.component.MainAppBar
import org.meshtastic.core.ui.component.MeshtasticDialog
import org.meshtastic.core.ui.icon.FilterList
import org.meshtastic.core.ui.icon.HelpOutline
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.Wifi
import org.meshtastic.feature.settings.component.AppInfoSection
import org.meshtastic.feature.settings.component.ExpressiveSection
import org.meshtastic.feature.settings.component.PersistenceSection
import org.meshtastic.feature.settings.component.PrivacySection
import org.meshtastic.feature.settings.navigation.ConfigRoute
import org.meshtastic.feature.settings.navigation.ModuleRoute
import org.meshtastic.feature.settings.radio.RadioConfigItemList
import org.meshtastic.feature.settings.radio.RadioConfigViewModel
import org.meshtastic.feature.settings.radio.component.EditDeviceProfileDialog
import org.meshtastic.feature.settings.util.LanguageUtils
import org.meshtastic.feature.settings.util.LanguageUtils.languageMap
import org.meshtastic.proto.DeviceProfile
import java.text.SimpleDateFormat
import java.util.Locale
import org.meshtastic.core.ui.util.AccessControlState
import org.meshtastic.core.ui.util.LocalAccessPermissions
import androidx.compose.runtime.LaunchedEffect

@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel,
    viewModel: RadioConfigViewModel,
    onClickNodeChip: (Int) -> Unit = {},
    onNavigate: (Route) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val permissions = LocalAccessPermissions.current
    val canEditSettings = permissions.canEditSettings

    val excludedModulesUnlocked by settingsViewModel.excludedModulesUnlocked.collectAsStateWithLifecycle()
    val localConfig by settingsViewModel.localConfig.collectAsStateWithLifecycle()
    val ourNode by settingsViewModel.ourNodeInfo.collectAsStateWithLifecycle()
    val isConnected by settingsViewModel.isConnected.collectAsStateWithLifecycle(false)
    val isOtaCapable by settingsViewModel.isOtaCapable.collectAsStateWithLifecycle()
    val destNode by viewModel.destNode.collectAsStateWithLifecycle()
    val state by viewModel.radioConfigState.collectAsStateWithLifecycle()

    var deviceProfile by remember { mutableStateOf<DeviceProfile?>(null) }
    var showEditDeviceProfileDialog by remember { mutableStateOf(false) }

    val stanThemePrefs = remember {
        context.getSharedPreferences("stan_theme", Context.MODE_PRIVATE)
    }
    var selectedColorTheme by remember {
        mutableStateOf(stanThemePrefs.getString("color_theme", "PURPLE") ?: "PURPLE")
    }
    var selectedAppearance by remember {
        mutableStateOf(stanThemePrefs.getString("appearance_mode", "DARK") ?: "DARK")
    }
    val currentColorKey = if (selectedColorTheme == "OLIVE") "OLIVE" else "PURPLE"
    val currentModeKey = if (selectedAppearance == "LIGHT") "LIGHT" else "DARK"

    val importConfigLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) {
                showEditDeviceProfileDialog = true
                it.data?.data?.let { uri ->
                    viewModel.importProfile(uri.toKmpUri()) { profile -> deviceProfile = profile }
                }
            }
        }

    val exportConfigLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) {
                val profile = deviceProfile
                it.data?.data?.let { uri ->
                    if (profile != null) {
                        viewModel.exportProfile(uri.toKmpUri(), profile)
                    }
                }
            }
        }

    if (showEditDeviceProfileDialog && permissions.canSeeAllSettings && permissions.canEditSettings) {
        EditDeviceProfileDialog(
            title =
                if (deviceProfile != null) {
                    stringResource(Res.string.import_configuration)
                } else {
                    stringResource(Res.string.export_configuration)
                },
            deviceProfile = deviceProfile ?: viewModel.currentDeviceProfile,
            onConfirm = {
                showEditDeviceProfileDialog = false
                if (deviceProfile != null) {
                    viewModel.installProfile(it)
                } else {
                    deviceProfile = it
                    val nodeName = (it.short_name ?: "").ifBlank { "node" }
                    val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
                    val dateStr = dateFormat.format(nowMillis.toInstant().toDate())
                    val fileName = "STAN_${nodeName}_${dateStr}_nodeConfig.cfg"
                    val intent =
                        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "application/*"
                            putExtra(Intent.EXTRA_TITLE, fileName)
                        }
                    exportConfigLauncher.launch(intent)
                }
            },
            onDismiss = {
                showEditDeviceProfileDialog = false
                deviceProfile = null
            },
        )
    }

    var showLanguagePickerDialog by rememberSaveable { mutableStateOf(false) }
    if (showLanguagePickerDialog && canEditSettings) {
        LanguagePickerDialog(
            readOnly = !permissions.canEditSettings,
            onDismiss = { showLanguagePickerDialog = false },
            onSelect = { languageTag ->
                if (AccessControlState.permissions.canEditSettings) {
                    settingsViewModel.setLocale(languageTag)
                }
            },
        )
    }

    var showColorThemeDialog by rememberSaveable { mutableStateOf(false) }
    if (showColorThemeDialog && canEditSettings) {
        TacticalOptionDialog(
            title = "Color Theme",
            options =
                listOf(
                    "PURPLE" to "Purple",
                    "OLIVE" to "Tactical Olive",
                ),
            selectedKey = currentColorKey,
            readOnly = !permissions.canEditSettings,
            onSelect = { choice ->
                if (!AccessControlState.permissions.canEditSettings) return@TacticalOptionDialog
                selectedColorTheme = choice
                stanThemePrefs.edit().putString("color_theme", choice).apply()
            },
            onDismiss = { showColorThemeDialog = false },
        )
    }

    var showAppearanceModeDialog by rememberSaveable { mutableStateOf(false) }
    if (showAppearanceModeDialog && canEditSettings) {
        TacticalOptionDialog(
            title = "Mode",
            options =
                listOf(
                    "DARK" to "Dark",
                    "LIGHT" to "Light",
                ),
            selectedKey = currentModeKey,
            readOnly = !permissions.canEditSettings,
            onSelect = { choice ->
                if (!AccessControlState.permissions.canEditSettings) return@TacticalOptionDialog
                selectedAppearance = choice
                stanThemePrefs.edit().putString("appearance_mode", choice).apply()
            },
            onDismiss = { showAppearanceModeDialog = false },
        )
    }

    LaunchedEffect(canEditSettings) {
        if (!canEditSettings) {
            showLanguagePickerDialog = false
            showColorThemeDialog = false
            showAppearanceModeDialog = false
            showEditDeviceProfileDialog = false
        }
    }

    Scaffold(
        containerColor = colorScheme.background,
        topBar = {
            val showBack = onBack != null && !state.isLocal
            MainAppBar(
                title = stringResource(Res.string.bottom_nav_settings),
                subtitle =
                    if (state.isLocal) {
                        ourNode?.user?.long_name
                    } else {
                        val remoteName = destNode?.user?.long_name ?: ""
                        stringResource(Res.string.remotely_administrating, remoteName)
                    },
                ourNode = ourNode,
                showNodeChip = ourNode != null && isConnected && state.isLocal,
                canNavigateUp = showBack,
                onNavigateUp = { onBack?.invoke() },
                actions = {},
                onClickChip = { node -> onClickNodeChip(node.num) },
            )
        },
    ) { paddingValues ->
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(paddingValues)
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ── BATTLEFIELD CONFIG — always visible ──
            ExpressiveSection(title = "Battlefield Config") {
                ListItem(
                    text = "Battlefield Config",
                    supportingText = "Operation ID, Mission ID, Unit Role & Mission Recorder",
                    leadingIcon = null,
                    trailingIcon = null,
                    enabled = permissions.canEditBattlefieldConfig,
                ) {
                    if (AccessControlState.permissions.canEditBattlefieldConfig) {
                        onNavigate(SettingsRoute.BattlefieldConfig)
                    }
                }
            }

            // ── HIDDEN IN STAN: User, LoRa, Channels, Security, Device/Module Config, Import/Export, Admin, Firmware, Clean DB ──
            if (IS_STAN_CONFIG) {
                RadioConfigItemList(
                    state = state,
                    isManaged = localConfig.security?.is_managed ?: false,
                    isOtaCapable = isOtaCapable,
                    onRouteClick = { route ->
                        val navRoute =
                            when (route) {
                                is ConfigRoute -> route.route
                                is ModuleRoute -> route.route
                                else -> null
                            }
                        navRoute?.let { onNavigate(it) }
                    },
                    onImport = {
                        if (!permissions.canSeeAllSettings || !permissions.canEditSettings) return@RadioConfigItemList
                        viewModel.clearPacketResponse()
                        deviceProfile = null
                        val intent =
                            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "application/*"
                            }
                        importConfigLauncher.launch(intent)
                    },
                    onExport = {
                        if (!permissions.canSeeAllSettings || !permissions.canEditSettings) return@RadioConfigItemList
                        viewModel.clearPacketResponse()
                        deviceProfile = null
                        showEditDeviceProfileDialog = true
                    },
                    onNavigate = onNavigate,
                )
            }

            if (state.isLocal) {
                if (permissions.canSeeAllSettings) {
                    PrivacySection(
                        analyticsAvailable = state.analyticsAvailable,
                        analyticsEnabled = viewModel.analyticsAllowedFlow.collectAsStateWithLifecycle(
                            true
                        ).value,
                        onToggleAnalytics = { viewModel.toggleAnalyticsAllowed() },
                        provideLocation = settingsViewModel.provideLocation.collectAsStateWithLifecycle().value,
                        onToggleLocation = { settingsViewModel.setProvideLocation(it) },
                        homoglyphEnabled = viewModel.homoglyphEncodingEnabledFlow.collectAsStateWithLifecycle(
                            false
                        ).value,
                        onToggleHomoglyph = { viewModel.toggleHomoglyphCharactersEncodingEnabled() },
                        startProvideLocation = { settingsViewModel.startProvidingLocation() },
                        stopProvideLocation = { settingsViewModel.stopProvidingLocation() },
                    )
                }

                // ── APPEARANCE — original position where AppearanceSection used to sit ──
                ExpressiveSection(title = "Appearance") {
                    ListItem(
                        text = "Color Theme",
                        supportingText = if (currentColorKey == "OLIVE") "Tactical Olive" else "Purple",
                        leadingIcon = null,
                        enabled = canEditSettings,
                    ) {
                        if (AccessControlState.permissions.canEditSettings) {
                            showColorThemeDialog = true
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
                    ListItem(
                        text = "Mode",
                        supportingText = if (currentModeKey == "LIGHT") "Light" else "Dark",
                        leadingIcon = null,
                        enabled = canEditSettings,
                    ) {
                        if (AccessControlState.permissions.canEditSettings) {
                            showAppearanceModeDialog = true
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
                    ListItem(
                        text = stringResource(Res.string.preferences_language),
                        leadingIcon = null,
                        enabled = canEditSettings,
                    ) {
                        if (AccessControlState.permissions.canEditSettings) {
                            showLanguagePickerDialog = true
                        }
                    }
                }

                // ── HIDDEN IN STAN: WiFi provisioning for mPWRD-OS ──
                if (IS_STAN_CONFIG && permissions.canSeeAllSettings) {
                    ExpressiveSection(title = stringResource(Res.string.wifi_devices)) {
                        ListItem(
                            text = stringResource(Res.string.wifi_devices),
                            leadingIcon = MeshtasticIcons.Wifi,
                        ) {
                            onNavigate(WifiProvisionRoute.WifiProvision())
                        }
                    }
                }
                if (permissions.canSeeAllSettings) {
                    ExpressiveSection(title = stringResource(Res.string.filter_settings)) {
                        ListItem(
                            text = stringResource(Res.string.filter_settings),
                            leadingIcon = MeshtasticIcons.FilterList,
                        ) {
                            onNavigate(SettingsRoute.FilterSettings)
                        }
                    }
                }

                // ── HIDDEN IN STAN: Device DB cache limit, Export rangetest packets, Export all packets ──
                if (IS_STAN_CONFIG && permissions.canSeeAllSettings) {
                    PersistenceSection(
                        cacheLimit = settingsViewModel.dbCacheLimit.collectAsStateWithLifecycle().value,
                        onSetCacheLimit = { settingsViewModel.setDbCacheLimit(it) },
                        nodeShortName = ourNode?.user?.short_name ?: "",
                        onExportData = { settingsViewModel.saveDataCsv(it.toKmpUri()) },
                    )
                }

                AppInfoSection(
                    appVersionName = settingsViewModel.appVersionName,
                    excludedModulesUnlocked = excludedModulesUnlocked,
                    onUnlockExcludedModules = {
                        if (permissions.canSeeAllSettings && permissions.canEditSettings) {
                            settingsViewModel.unlockExcludedModules()
                        }
                    },
                    onShowAppIntro = {
                        if (permissions.canEditSettings) {
                            settingsViewModel.showAppIntro()
                        }
                    },
                    onNavigateToAbout = { onNavigate(SettingsRoute.About) },
                )
            }

            // ── HIDDEN IN STAN: Drone Detection Alarm Audio ──
            if (IS_STAN_CONFIG && permissions.canSeeAllSettings) {
                val sharedPrefs = remember { context.getSharedPreferences("battlefield_alerts", Context.MODE_PRIVATE) }
                var alarmSoundOn by remember { mutableStateOf(sharedPrefs.getBoolean("drone_alarm_sound", true)) }

                ExpressiveSection(title = "Drone Detection Configuration") {
                    ListItem(
                        text = "Drone Detection Alarm Audio",
                        supportingText =
                            if (alarmSoundOn) {
                                "Siren enabled on target acquisition"
                            } else {
                                "Silent monitoring mode active"
                            },
                        leadingIcon = MeshtasticIcons.HelpOutline,
                        trailingIcon = null,
                    ) {
                        val nextValue = !alarmSoundOn
                        alarmSoundOn = nextValue
                        sharedPrefs.edit().putBoolean("drone_alarm_sound", nextValue).apply()
                        android.util.Log.d(
                            "SettingsAlert",
                            "Drone alarm sound written directly to preferences: $nextValue",
                        )
                    }
                }
            }

            // ── Account Logout — always visible ──
            ExpressiveSection(title = "Account") {
                Button(
                    onClick = {
                        context
                            .getSharedPreferences("stan_auth", Context.MODE_PRIVATE)
                            .edit()
                            .putBoolean("is_logged_in", false)
                            .remove("access_role")
                            .apply()
                        AccessControlState.resetToViewOnly()
                    },
                    shape = RoundedCornerShape(3.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = colorScheme.error,
                            contentColor = colorScheme.onError,
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "LOGOUT",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = colorScheme.onError,
                    )
                }
            }

            // ── Emergency Data Wipe — always visible ──
            EmergencyWipeSection()
        }
    }
}

@Composable
private fun TacticalOptionDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    readOnly: Boolean = false,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    MeshtasticDialog(
        title = title,
        onDismiss = onDismiss,
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (readOnly) {
                    Text(
                        text = "Read-only in View mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
                options.forEach { (key, label) ->
                    val isSelected = key == selectedKey
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !readOnly) {
                                    onSelect(key)
                                    onDismiss()
                                }
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                            colors =
                                RadioButtonDefaults.colors(
                                    selectedColor = colorScheme.primary,
                                    unselectedColor = colorScheme.onSurfaceVariant,
                                ),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) colorScheme.primary else colorScheme.onSurface,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun LanguagePickerDialog(
    readOnly: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    MeshtasticDialog(
        title = stringResource(Res.string.preferences_language),
        onDismiss = onDismiss,
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (readOnly) {
                    Text(
                        text = "Read-only in View mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
                languageMap().forEach { (languageTag, languageName) ->
                    ListItem(text = languageName, trailingIcon = null) {
                        if (!readOnly && AccessControlState.permissions.canEditSettings) {
                            LanguageUtils.setAppLocale(languageTag)
                            onSelect(languageTag)
                            onDismiss()
                        }
                    }
                }
            }
        },
    )
}