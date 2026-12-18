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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.meshtastic.core.model.Node
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.ic_meshtastic
import org.meshtastic.core.resources.navigate_back
import org.meshtastic.core.ui.icon.ArrowBack
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.util.LocalEventBranding
import org.meshtastic.core.ui.util.SnackbarManager

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MainAppBar(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String? = null,
    ourNode: Node?,
    showNodeChip: Boolean,
    canNavigateUp: Boolean,
    onNavigateUp: () -> Unit,
    actions: @Composable () -> Unit,
    onClickChip: (Node) -> Unit,
    brandingContent: @Composable () -> Unit = { EventAwareBranding() },
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(modifier = modifier) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!canNavigateUp) {
                        Box(
                            modifier =
                                Modifier
                                    .width(3.dp)
                                    .height(18.dp)
                                    .background(colorScheme.primary, RoundedCornerShape(1.dp)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = colorScheme.onSurface,
                    )
                }
            },
            subtitle = {
                subtitle?.let {
                    Text(
                        text = it,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            },
            modifier = Modifier,
            if (canNavigateUp) {
                {
                    IconButton(onClick = onNavigateUp) {
                        Icon(
                            imageVector = MeshtasticIcons.ArrowBack,
                            contentDescription = stringResource(Res.string.navigate_back),
                            tint = colorScheme.onSurface,
                        )
                    }
                }
            } else {
                { brandingContent() }
            },
            actions = {
                TopBarActions(
                    ourNode = ourNode,
                    showNodeChip = showNodeChip,
                    actions = actions,
                    onClickChip = onClickChip,
                )
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.surfaceContainerLow,
                    scrolledContainerColor = colorScheme.surfaceContainer,
                    navigationIconContentColor = colorScheme.onSurface,
                    titleContentColor = colorScheme.onSurface,
                    actionIconContentColor = colorScheme.onSurface,
                ),
        )
        HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
    }
}

/** Reads [LocalEventBranding] to show event artwork (with tap -> snackbar), or the app logo in a bordered badge. */
@Composable
private fun EventAwareBranding() {
    val eventEdition = LocalEventBranding.current
    val iconRes = eventEdition?.iconRes
    val badgeShape = RoundedCornerShape(4.dp)
    val badgeModifier =
        Modifier
            .padding(start = 10.dp, end = 4.dp)
            .size(32.dp)
            .clip(badgeShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, badgeShape)

    if (iconRes != null) {
        val scope = rememberCoroutineScope()
        val snackbarManager = koinInject<SnackbarManager>()
        Image(
            painter = painterResource(iconRes),
            contentDescription = eventEdition.name,
            contentScale = ContentScale.Fit,
            modifier =
                badgeModifier.clickable(role = Role.Button) {
                    scope.launch {
                        val message = getString(eventEdition.welcomeMessageRes)
                        snackbarManager.showSnackbar(message)
                    }
                },
        )
    } else {
        Image(
            painter = painterResource(Res.drawable.ic_meshtastic),
            contentDescription = "Logo",
            contentScale = ContentScale.Fit,
            modifier = badgeModifier,
        )
    }
}

@Composable
private fun TopBarActions(
    ourNode: Node?,
    showNodeChip: Boolean,
    actions: @Composable () -> Unit,
    onClickChip: (Node) -> Unit,
) {
    AnimatedVisibility(visible = showNodeChip, enter = fadeIn(), exit = fadeOut()) {
        ourNode?.let { node ->
            HostNodeBadge(
                modifier = Modifier.padding(end = 6.dp),
                node = node,
                onClick = onClickChip,
            )
        }
    }

    actions()
}

/** Compact bordered status badge for the connected host node, displaying Long Name instead of a colored pill. */
@Composable
private fun HostNodeBadge(
    modifier: Modifier = Modifier,
    node: Node,
    onClick: (Node) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val (_, nodeColor) = node.colors
    val accentColor = if (node.isIgnored) colorScheme.outline else Color(nodeColor)
    val displayName =
        node.user.long_name.ifBlank {
            node.user.short_name.ifEmpty { "???" }
        }

    Surface(
        onClick = { onClick(node) },
        modifier =
            modifier
                .widthIn(max = 140.dp)
                .semantics { contentDescription = displayName },
        shape = RoundedCornerShape(3.dp),
        color = colorScheme.surfaceContainerHigh,
        contentColor = colorScheme.onSurface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .background(accentColor, RoundedCornerShape(1.dp)),
            )
            Text(
                text = displayName,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                textDecoration = TextDecoration.LineThrough.takeIf { node.isIgnored },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}