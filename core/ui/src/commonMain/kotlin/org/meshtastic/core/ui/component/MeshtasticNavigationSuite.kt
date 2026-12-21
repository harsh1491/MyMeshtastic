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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

private val COMPACT_DOCK_BREAKPOINT = 600.dp

/**
 * Unified bottom tactical navigation shell replacing Material 3's pill bar and tablet side rail.
 * Uses a compact centered inline dock on wide screens (>= 600.dp) and a stacked bar on narrow screens.
 * Optional [trailingTabContent] renders to the right of the last tab (e.g., mission recorder control).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeshtasticNavigationSuite(
    multiBackstack: MultiBackstack,
    uiViewModel: UIViewModel,
    modifier: Modifier = Modifier,
    trailingTabContent: (@Composable (isCompactDock: Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val connectionState by uiViewModel.connectionState.collectAsStateWithLifecycle()
    val unreadMessageCount by uiViewModel.unreadMessageCount.collectAsStateWithLifecycle()
    val selectedDevice by uiViewModel.currentDeviceAddressFlow.collectAsStateWithLifecycle()

    val currentTabRoute = multiBackstack.currentTabRoute
    val topLevelDestination = TopLevelDestination.fromNavKey(currentTabRoute)

    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val showBottomBar = !isImeVisible
    val hasTrailingAction = trailingTabContent != null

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

    BoxWithConstraints(
        modifier = modifier.fillMaxSize().background(colorScheme.background),
    ) {
        val useCompactDock = maxWidth >= COMPACT_DOCK_BREAKPOINT
        val tabCount = orderedDestinations.size.coerceAtLeast(1)
        val trailingSlotWidth =
            if (hasTrailingAction) {
                if (maxWidth >= 760.dp) 136.dp else 112.dp
            } else {
                0.dp
            }
        val separatorAllowance = if (hasTrailingAction) 6.dp else 5.dp
        val availableForTabs = (maxWidth - 28.dp - separatorAllowance - trailingSlotWidth).coerceAtLeast(0.dp)
        val dockTabWidth = (availableForTabs / tabCount).coerceIn(72.dp, 120.dp)

        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(
                            if (showBottomBar) {
                                Modifier.consumeWindowInsets(
                                    WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
                                )
                            } else {
                                Modifier
                            },
                        ),
            ) {
                content()
            }

            if (showBottomBar) {
                HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
                if (useCompactDock) {
                    TacticalCenteredDockBar(
                        destinations = orderedDestinations,
                        topLevelDestination = topLevelDestination,
                        tabWidth = dockTabWidth,
                        trailingSlotWidth = trailingSlotWidth,
                        trailingTabContent = trailingTabContent,
                        connectionState = connectionState,
                        unreadMessageCount = unreadMessageCount,
                        selectedDevice = selectedDevice,
                        uiViewModel = uiViewModel,
                        onSelect = { destination ->
                            handleNavigation(destination, topLevelDestination, multiBackstack, uiViewModel)
                        },
                    )
                } else {
                    TacticalBottomBar(
                        destinations = orderedDestinations,
                        topLevelDestination = topLevelDestination,
                        trailingTabContent = trailingTabContent,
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
    }
}

@Composable
private fun TacticalCenteredDockBar(
    destinations: List<TopLevelDestination>,
    topLevelDestination: TopLevelDestination?,
    tabWidth: Dp,
    trailingSlotWidth: Dp,
    trailingTabContent: (@Composable (isCompactDock: Boolean) -> Unit)?,
    connectionState: ConnectionState,
    unreadMessageCount: Int,
    selectedDevice: String?,
    uiViewModel: UIViewModel,
    onSelect: (TopLevelDestination) -> Unit,
) {
    val dockShape = RoundedCornerShape(3.dp)

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(colorScheme.surfaceContainerLow)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 12.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .height(44.dp)
                    .clip(dockShape)
                    .background(colorScheme.surfaceContainer)
                    .border(BorderStroke(1.dp, colorScheme.outlineVariant), dockShape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEachIndexed { index, destination ->
                if (index > 0) {
                    Box(
                        modifier =
                            Modifier
                                .width(1.dp)
                                .height(22.dp)
                                .background(colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    )
                }

                val isSelected = destination == topLevelDestination
                Box(
                    modifier =
                        Modifier
                            .width(tabWidth)
                            .fillMaxHeight()
                            .background(
                                if (isSelected) colorScheme.primary.copy(alpha = 0.14f)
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
                                    .height(3.dp)
                                    .background(colorScheme.primary),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NavigationIconContent(
                            destination = destination,
                            isSelected = isSelected,
                            connectionState = connectionState,
                            unreadMessageCount = unreadMessageCount,
                            selectedDevice = selectedDevice,
                            uiViewModel = uiViewModel,
                            iconSize = 18.dp,
                            showBadgeOnIcon = false,
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = destination.tacticalLabel(),
                            color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.7.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (destination == TopLevelDestination.Conversations && unreadMessageCount > 0) {
                            Spacer(modifier = Modifier.width(4.dp))
                            UnreadCountBadge(unreadMessageCount = unreadMessageCount)
                        }
                    }
                }
            }

            if (trailingTabContent != null) {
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
                            .width(trailingSlotWidth)
                            .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    trailingTabContent(true)
                }
            }
        }
    }
}

@Composable
private fun TacticalBottomBar(
    destinations: List<TopLevelDestination>,
    topLevelDestination: TopLevelDestination?,
    trailingTabContent: (@Composable (isCompactDock: Boolean) -> Unit)?,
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
                        iconSize = 22.dp,
                        showBadgeOnIcon = true,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = destination.tacticalLabel(),
                        color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.7.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (trailingTabContent != null) {
            Box(
                modifier =
                    Modifier
                        .width(1.dp)
                        .height(36.dp)
                        .background(colorScheme.outlineVariant),
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(60.dp),
                contentAlignment = Alignment.Center,
            ) {
                trailingTabContent(false)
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
    iconSize: Dp,
    showBadgeOnIcon: Boolean,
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
            modifier = Modifier.size(iconSize + 2.dp),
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
                        if (showBadgeOnIcon && destination == TopLevelDestination.Conversations) {
                            var lastNonZeroCount by remember { mutableIntStateOf(unreadMessageCount) }
                            if (unreadMessageCount > 0) {
                                lastNonZeroCount = unreadMessageCount
                            }
                            AnimatedVisibility(
                                visible = unreadMessageCount > 0,
                                enter = scaleIn() + fadeIn(),
                                exit = scaleOut() + fadeOut(),
                            ) {
                                UnreadCountBadge(unreadMessageCount = lastNonZeroCount)
                            }
                        }
                    },
                ) {
                    Crossfade(isSelected, label = "BottomBarIcon") { isSelectedState ->
                        Icon(
                            imageVector = vectorResource(destination.icon),
                            contentDescription = stringResource(destination.label),
                            tint = if (isSelectedState) colorScheme.primary else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(iconSize),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnreadCountBadge(unreadMessageCount: Int) {
    Box(
        modifier =
            Modifier
                .background(colorScheme.error, RoundedCornerShape(2.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (unreadMessageCount > 99) "99+" else unreadMessageCount.toString(),
            color = colorScheme.onError,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}