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
package org.meshtastic.feature.messaging.ui.contact

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.meshtastic.core.common.util.DateFormatter
import org.meshtastic.core.model.Contact
import org.meshtastic.core.ui.component.SecurityIcon
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.VolumeOff
import org.meshtastic.proto.ChannelSet

@Suppress("LongMethod")
@Composable
fun ContactItem(
    contact: Contact,
    selected: Boolean,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onNodeChipClick: () -> Unit = {},
    channels: ChannelSet? = null,
) = with(contact) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)

    val containerColor =
        when {
            selected -> colorScheme.primary.copy(alpha = 0.16f)
            isActive -> colorScheme.surfaceContainerHigh
            else -> colorScheme.surfaceContainerLow
        }
    val borderColor =
        when {
            selected -> colorScheme.primary
            isActive -> colorScheme.primary.copy(alpha = 0.6f)
            else -> colorScheme.outlineVariant
        }
    val borderWidth = if (selected) 1.5.dp else 1.dp

    val nodeColorsPair = contact.nodeColors
    val accentBarColor =
        when {
            selected -> colorScheme.primary
            nodeColorsPair != null -> Color(nodeColorsPair.second)
            else -> colorScheme.primary
        }

    Card(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .clip(shape)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .semantics { contentDescription = shortName },
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(borderWidth, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawRect(
                            color = accentBarColor,
                            topLeft = Offset.Zero,
                            size = Size(3.dp.toPx(), size.height),
                        )
                    }
                    .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        ) {
            ContactHeader(contact = contact, channels = channels, onNodeChipClick = onNodeChipClick)
            ChatMetadata(modifier = Modifier.padding(top = 5.dp), contact = contact)
        }
    }
}

@Composable
private fun ContactHeader(
    contact: Contact,
    channels: ChannelSet?,
    modifier: Modifier = Modifier,
    onNodeChipClick: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onNodeChipClick,
            modifier =
                Modifier
                    .widthIn(min = 48.dp, max = 72.dp)
                    .height(26.dp)
                    .semantics { contentDescription = contact.shortName },
            shape = RoundedCornerShape(2.dp),
            color = colorScheme.surfaceContainerHighest,
            contentColor = colorScheme.onSurface,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = contact.shortName.ifEmpty { "???" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Show unlock icon for broadcast with default PSK
        val isBroadcast =
            with(contact.contactKey) {
                getOrNull(1) == '^' || endsWith("^all") || endsWith("^broadcast")
            }

        if (isBroadcast && channels != null) {
            val channelIndex = contact.contactKey.firstOrNull()?.digitToIntOrNull()
            channelIndex?.let { index -> SecurityIcon(channels, index) }
        }

        Text(
            modifier = Modifier.padding(start = 8.dp, end = 6.dp).weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            text = contact.longName,
        )
        Text(
            text = contact.lastMessageTime?.let { DateFormatter.formatShortDate(it) }.orEmpty(),
            color = colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}

private const val UNREAD_MESSAGE_LIMIT = 99

@Composable
private fun ChatMetadata(contact: Contact, modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = contact.lastMessageText.orEmpty(),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            overflow = TextOverflow.Ellipsis,
            maxLines = 2,
        )
        AnimatedVisibility(visible = contact.isMuted) {
            Icon(
                modifier = Modifier.padding(start = 6.dp).size(16.dp),
                imageVector = MeshtasticIcons.VolumeOff,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(modifier = Modifier.padding(start = 6.dp), visible = contact.unreadCount > 0) {
            val text =
                if (contact.unreadCount > UNREAD_MESSAGE_LIMIT) {
                    "$UNREAD_MESSAGE_LIMIT+"
                } else {
                    contact.unreadCount.toString()
                }

            Text(
                text = text,
                modifier =
                    Modifier
                        .background(colorScheme.primary, shape = RoundedCornerShape(2.dp))
                        .defaultMinSize(minWidth = 22.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                textAlign = TextAlign.Center,
                color = colorScheme.onPrimary,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}