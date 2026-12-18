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
package org.meshtastic.core.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.meshtastic.core.model.ConnectionState
import org.meshtastic.core.model.DeviceType
import org.meshtastic.core.navigation.ContactsRoute
import org.meshtastic.core.navigation.MultiBackstack
import org.meshtastic.core.navigation.NodesRoute
import org.meshtastic.core.navigation.TopLevelDestination
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.connected
import org.meshtastic.core.resources.connecting
import org.meshtastic.core.resources.device_sleeping
import org.meshtastic.core.resources.disconnected
import org.meshtastic.core.ui.navigation.icon
import org.meshtastic.core.ui.viewmodel.UIViewModel

/**
 * Custom adaptive tactical navigation shell replacing Material 3's rounded pill bar/rail.
 * Preserves [MultiBackstack] tab histories, tooltips, unread badge, and connection activity indicator.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MeshtasticNavigationSuite(
    multiBackstack: MultiBackstack,
    uiViewModel: UIViewModel,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val connectionState by uiViewModel.connectionState.collectAsStateWithLifecycle()
    val unreadMessageCount by uiViewModel.unreadMessageCount.collectAsStateWithLifecycle()
    val selectedDevice by uiViewModel.currentDeviceAddressFlow.collectAsStateWithLifecycle()

    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val currentTabRoute = multiBackstack.currentTabRoute
    val topLevelDestination = TopLevelDestination.fromNavKey(currentTabRoute)

    val layoutType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo).coerceNavigationType()
    val useRail = layoutType == NavigationSuiteType.NavigationRail

    val orderedDestinations =
        remember {
            val preferred =
                listOf(
                    TopLevelDestination.Connections,
                    TopLevelDestination.Map,
                    TopLevelDestination.Nodes,
                    TopLevelDestination.Conversations,
                    TopLevelDestination.Settings,
                )
            preferred.filter { it in TopLevelDestination.entries } +
                    TopLevelDestination.entries.filterNot { it in preferred }
        }

    if (useRail) {
        Row(
            modifier = modifier.fillMaxSize().background(colorScheme.background),
        ) {
            TacticalNavigationRail(
                destinations = orderedDestinations,
                topLevelDestination = topLevelDestination,
                connectionState = connectionState,
                unreadMessageCount = unreadMessageCount,
                selectedDevice = selectedDevice,
                uiViewModel = uiViewModel,
                onSelect = { destination ->
                    handleNavigation(destination, topLevelDestination, multiBackstack, uiViewModel)
                },
            )
            Box(
                modifier =
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colorScheme.outlineVariant),
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Start)),
            ) {
                content()
            }
        }
    } else {
        Column(
            modifier = modifier.fillMaxSize().background(colorScheme.background),
        ) {
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
            ) {
                content()
            }
            HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
            TacticalBottomBar(
                destinations = orderedDestinations,
                topLevelDestination = topLevelDestination,
                connectionState = connectionState,
                unreadMessageCount = unreadMessageCount,
                selectedDevice = selectedDevice,
                uiViewModel = uiViewModel,
                onSelect = { destination ->
                    handleNavigation(destination, topLevelDestination, multiBackstack, uiViewModel)
                },
            )
        }
    }
}

@Composable
private fun TacticalBottomBar(
    destinations: List<TopLevelDestination>,
    topLevelDestination: TopLevelDestination?,
    connectionState: ConnectionState,
    unreadMessageCount: Int,
    selectedDevice: String?,
    uiViewModel: UIViewModel,
    onSelect: (TopLevelDestination) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(colorScheme.surfaceContainerLow)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        destinations.forEach { destination ->
            val isSelected = destination == topLevelDestination
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(60.dp)
                        .background(
                            if (isSelected) colorScheme.primary.copy(alpha = 0.12f)
                            else Color.Transparent,
                        )
                        .clickable(role = Role.Tab) { onSelect(destination) },
            ) {
                if (isSelected) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(colorScheme.primary),
                    )
                }
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    NavigationIconContent(
                        destination = destination,
                        isSelected = isSelected,
                        connectionState = connectionState,
                        unreadMessageCount = unreadMessageCount,
                        selectedDevice = selectedDevice,
                        uiViewModel = uiViewModel,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = destination.tacticalLabel(),
                        color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TacticalNavigationRail(
    destinations: List<TopLevelDestination>,
    topLevelDestination: TopLevelDestination?,
    connectionState: ConnectionState,
    unreadMessageCount: Int,
    selectedDevice: String?,
    uiViewModel: UIViewModel,
    onSelect: (TopLevelDestination) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxHeight()
                .width(72.dp)
                .background(colorScheme.surfaceContainerLow)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        destinations.forEach { destination ->
            val isSelected = destination == topLevelDestination
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .background(
                            if (isSelected) colorScheme.primary.copy(alpha = 0.12f)
                            else Color.Transparent,
                        )
                        .clickable(role = Role.Tab) { onSelect(destination) },
            ) {
                if (isSelected) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.CenterStart)
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(colorScheme.primary),
                    )
                }
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    NavigationIconContent(
                        destination = destination,
                        isSelected = isSelected,
                        connectionState = connectionState,
                        unreadMessageCount = unreadMessageCount,
                        selectedDevice = selectedDevice,
                        uiViewModel = uiViewModel,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = destination.tacticalLabel(),
                        color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopLevelDestination.tacticalLabel(): String = when (this) {
    TopLevelDestination.Connections -> "LINK"
    TopLevelDestination.Map -> "MAP"
    TopLevelDestination.Nodes -> "UNITS"
    TopLevelDestination.Conversations -> "COMMS"
    TopLevelDestination.Settings -> "CONFIG"
}

/**
 * Caps [NavigationSuiteType] so that expanded/extra-large widths still use a NavigationRail instead of promoting to a
 * permanent NavigationDrawer.
 */
private fun NavigationSuiteType.coerceNavigationType(): NavigationSuiteType = when (this) {
    NavigationSuiteType.NavigationDrawer -> NavigationSuiteType.NavigationRail
    else -> this
}

private fun handleNavigation(
    destination: TopLevelDestination,
    topLevelDestination: TopLevelDestination?,
    multiBackstack: MultiBackstack,
    uiViewModel: UIViewModel,
) {
    val isRepress = destination == topLevelDestination
    if (isRepress) {
        val currentKey = multiBackstack.activeBackStack.lastOrNull()
        when (destination) {
            TopLevelDestination.Nodes -> {
                val onNodesList = currentKey is NodesRoute.Nodes
                if (!onNodesList) {
                    multiBackstack.navigateTopLevel(destination.route)
                } else {
                    uiViewModel.emitScrollToTopEvent(ScrollToTopEvent.NodesTabPressed)
                }
            }

            TopLevelDestination.Conversations -> {
                val onConversationsList = currentKey is ContactsRoute.Contacts
                if (!onConversationsList) {
                    multiBackstack.navigateTopLevel(destination.route)
                } else {
                    uiViewModel.emitScrollToTopEvent(ScrollToTopEvent.ConversationsTabPressed)
                }
            }

            else -> {
                if (currentKey != destination.route) {
                    multiBackstack.navigateTopLevel(destination.route)
                }
            }
        }
    } else {
        multiBackstack.navigateTopLevel(destination.route)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NavigationIconContent(
    destination: TopLevelDestination,
    isSelected: Boolean,
    connectionState: ConnectionState,
    unreadMessageCount: Int,
    selectedDevice: String?,
    uiViewModel: UIViewModel,
) {
    val isConnectionsRoute = destination == TopLevelDestination.Connections

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip {
                Text(
                    if (isConnectionsRoute) {
                        when (connectionState) {
                            ConnectionState.Connected -> stringResource(Res.string.connected)
                            ConnectionState.Connecting -> stringResource(Res.string.connecting)
                            ConnectionState.DeviceSleep -> stringResource(Res.string.device_sleeping)
                            ConnectionState.Disconnected -> stringResource(Res.string.disconnected)
                        }
                    } else {
                        stringResource(destination.label)
                    },
                )
            }
        },
        state = rememberTooltipState(),
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isConnectionsRoute) {
                AnimatedConnectionsNavIcon(
                    connectionState = connectionState,
                    deviceType = DeviceType.fromAddress(selectedDevice ?: "NoDevice"),
                    meshActivityFlow = uiViewModel.meshActivity,
                )
            } else {
                BadgedBox(
                    badge = {
                        if (destination == TopLevelDestination.Conversations) {
                            var lastNonZeroCount by remember { mutableIntStateOf(unreadMessageCount) }
                            if (unreadMessageCount > 0) {
                                lastNonZeroCount = unreadMessageCount
                            }
                            AnimatedVisibility(
                                visible = unreadMessageCount > 0,
                                enter = scaleIn() + fadeIn(),
                                exit = scaleOut() + fadeOut(),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .background(colorScheme.error, RoundedCornerShape(2.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (lastNonZeroCount > 99) "99+" else lastNonZeroCount.toString(),
                                        color = colorScheme.onError,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    },
                ) {
                    Crossfade(isSelected, label = "BottomBarIcon") { isSelectedState ->
                        Icon(
                            imageVector = vectorResource(destination.icon),
                            contentDescription = stringResource(destination.label),
                            tint = if (isSelectedState) colorScheme.primary else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}