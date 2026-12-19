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
package org.meshtastic.feature.messaging.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.model.Message
import org.meshtastic.core.model.MessageStatus
import org.meshtastic.core.model.Node
import org.meshtastic.core.model.Reaction
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.a11y_message_from
import org.meshtastic.core.resources.filter_message_label
import org.meshtastic.core.resources.reply
import org.meshtastic.core.ui.component.AutoLinkText
import org.meshtastic.core.ui.component.NodeChip
import org.meshtastic.core.ui.component.Rssi
import org.meshtastic.core.ui.component.Snr
import org.meshtastic.core.ui.component.TransportIcon
import org.meshtastic.core.ui.emoji.EmojiPickerDialog
import org.meshtastic.core.ui.icon.FormatQuote
import org.meshtastic.core.ui.icon.HopCount
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.util.createClipEntry

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun MessageItem(
    modifier: Modifier = Modifier,
    node: Node,
    ourNode: Node,
    message: Message,
    selected: Boolean,
    inSelectionMode: Boolean = false,
    onReply: () -> Unit = {},
    sendReaction: (String) -> Unit = {},
    onShowReactions: () -> Unit = {},
    showUserName: Boolean = true,
    emojis: List<Reaction> = emptyList(),
    quickEmojis: List<String> = listOf("👍", "👎", "😂", "🔥", "❤️", "😮"),
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onDoubleClick: () -> Unit = {},
    onSelect: () -> Unit = {},
    onDelete: () -> Unit = {},
    onClickChip: (Node) -> Unit = {},
    onNavigateToOriginalMessage: (Int) -> Unit = {},
    onStatusClick: () -> Unit = {},
    hasSamePrev: Boolean = false,
    hasSameNext: Boolean = false,
) = Column(
    modifier =
        modifier
            .fillMaxWidth()
            .padding(
                top =
                    if (showUserName) {
                        8.dp
                    } else {
                        2.dp
                    },
            ),
) {
    val colorScheme = MaterialTheme.colorScheme
    var activeSheet by remember { mutableStateOf<ActiveSheet?>(null) }
    val clipboardManager = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLocal = node.num == ourNode.num

    if (activeSheet != null) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            sheetState = sheetState,
            containerColor = colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
        ) {
            when (activeSheet) {
                ActiveSheet.Actions -> {
                    MessageActionsContent(
                        quickEmojis = quickEmojis,
                        onReply = {
                            activeSheet = null
                            onReply()
                        },
                        onReact = { emoji ->
                            activeSheet = null
                            sendReaction(emoji)
                        },
                        onMoreReactions = { activeSheet = ActiveSheet.Emoji },
                        onCopy = {
                            activeSheet = null
                            coroutineScope.launch {
                                clipboardManager.setClipEntry(createClipEntry(message.text, "message"))
                            }
                        },
                        onSelect = {
                            activeSheet = null
                            onSelect()
                        },
                        onDelete = {
                            activeSheet = null
                            onDelete()
                        },
                        statusString = message.getStatusStringRes(),
                        status = if (isLocal) message.status else null,
                        onStatus = onStatusClick,
                    )
                }

                ActiveSheet.Emoji -> {
                    EmojiPickerDialog(
                        onDismiss = { activeSheet = null },
                        onConfirm = { emoji ->
                            activeSheet = null
                            sendReaction(emoji)
                        },
                    )
                }

                null -> {}
            }
        }
    }

    val containsBel = message.text.contains('\u0007')
    val accentBarColor =
        when {
            containsBel -> colorScheme.error
            message.fromLocal -> colorScheme.primary
            node.isIgnored -> colorScheme.outline
            else -> Color(node.colors.second)
        }

    val containerColor =
        when {
            inSelectionMode && selected -> colorScheme.primary.copy(alpha = 0.16f)
            inSelectionMode && !selected -> colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
            message.filtered -> colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
            message.fromLocal -> colorScheme.surfaceContainerHigh
            else -> colorScheme.surfaceContainerLow
        }

    val borderColor =
        when {
            containsBel -> colorScheme.error
            inSelectionMode && selected -> colorScheme.primary
            message.fromLocal -> colorScheme.primary.copy(alpha = 0.55f)
            else -> colorScheme.outlineVariant
        }
    val borderWidth = if (containsBel || (inSelectionMode && selected)) 1.5.dp else 1.dp

    val contentColor = if (message.filtered) colorScheme.onSurfaceVariant else colorScheme.onSurface
    val metadataStyle =
        MaterialTheme.typography.labelSmall.copy(
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.4.sp,
        )
    val messageShape =
        getMessageBubbleShape(
            cornerRadius = 3.dp,
            isSender = message.fromLocal,
            hasSamePrev = hasSamePrev,
            hasSameNext = hasSameNext,
        )

    val senderName =
        if (message.fromLocal) {
            ourNode.user.long_name.ifBlank { ourNode.user.short_name.ifBlank { ourNode.user.id } }
        } else {
            node.user.long_name.ifBlank { node.user.short_name.ifBlank { node.user.id } }
        }
    val messageA11yText = stringResource(Res.string.a11y_message_from, senderName, message.text)

    if (showUserName && !message.fromLocal) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NodeChip(node = node, onClick = onClickChip, modifier = Modifier.height(24.dp))
            Text(
                text = senderName,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = "RX",
                style = metadataStyle,
                color = colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
            )
        }
    }

    val contentStartPad = if (message.fromLocal) 10.dp else 13.dp
    val contentEndPad = if (message.fromLocal) 13.dp else 10.dp

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    start = if (message.fromLocal) 28.dp else 8.dp,
                    end = if (message.fromLocal) 8.dp else 28.dp,
                )
                .clip(messageShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        onLongClick()
                        if (!inSelectionMode) {
                            activeSheet = ActiveSheet.Actions
                        }
                    },
                    onDoubleClick = onDoubleClick,
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = messageA11yText
                    role = Role.Button
                },
        color = containerColor,
        contentColor = contentColor,
        shape = messageShape,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val barWidth = 3.dp.toPx()
                        val x = if (message.fromLocal) size.width - barWidth else 0f
                        drawRect(
                            color = accentBarColor,
                            topLeft = Offset(x, 0f),
                            size = Size(barWidth, size.height),
                        )
                    },
        ) {
            OriginalMessageSnippet(
                modifier = Modifier.fillMaxWidth(),
                message = message,
                ourNode = ourNode,
                onNavigateToOriginalMessage = onNavigateToOriginalMessage,
            )

            AutoLinkText(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = contentStartPad, end = contentEndPad, top = 7.dp, bottom = 6.dp),
            )

            HorizontalDivider(
                thickness = 0.5.dp,
                color = colorScheme.outlineVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = contentStartPad, end = contentEndPad),
            )

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = contentStartPad, end = contentEndPad, top = 4.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (message.fromLocal) {
                    Text(
                        text = "TX",
                        style = metadataStyle,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary,
                    )
                    DispatchStatusBadge(status = message.status ?: MessageStatus.UNKNOWN)
                } else {
                    if (message.hopsAway == 0 && !message.viaMqtt) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Snr(message.snr)
                            Rssi(message.rssi)
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = MeshtasticIcons.HopCount,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text =
                                    if (message.hopsAway >= 0) {
                                        "H:${message.hopsAway}"
                                    } else {
                                        "H:?"
                                    },
                                style = metadataStyle,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TransportIcon(
                        transport = message.transportMechanism,
                        viaMqtt = message.viaMqtt,
                        modifier = Modifier.size(14.dp),
                    )
                }

                if (containsBel) {
                    Text(
                        text = "ALERT",
                        style = metadataStyle,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.error,
                    )
                }

                if (message.filtered) {
                    Text(
                        text = stringResource(Res.string.filter_message_label),
                        style = metadataStyle,
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Text(
                    text = message.time,
                    style = metadataStyle,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    ReactionRow(
        modifier =
            Modifier
                .align(if (message.fromLocal) Alignment.End else Alignment.Start)
                .padding(
                    start = if (message.fromLocal) 28.dp else 8.dp,
                    end = if (message.fromLocal) 8.dp else 28.dp,
                    top = 2.dp,
                ),
        reactions = if (message.fromLocal) emojis.reversed() else emojis,
        myId = ourNode.user.id,
        onSendReaction = sendReaction,
        onShowReactions = onShowReactions,
    )
}

@Composable
private fun DispatchStatusBadge(status: MessageStatus) {
    val colorScheme = MaterialTheme.colorScheme
    val (label, badgeColor) =
        when (status) {
            MessageStatus.QUEUED -> "WAIT" to colorScheme.onSurfaceVariant
            MessageStatus.ENROUTE -> "TX" to colorScheme.tertiary
            MessageStatus.SFPP_ROUTING -> "ROUTE" to colorScheme.tertiary
            MessageStatus.DELIVERED -> "ACK" to colorScheme.primary
            MessageStatus.RECEIVED -> "ACK" to colorScheme.primary
            MessageStatus.SFPP_CONFIRMED -> "ACK" to colorScheme.primary
            MessageStatus.ERROR -> "FAIL" to colorScheme.error
            MessageStatus.UNKNOWN -> "---" to colorScheme.onSurfaceVariant
        }

    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = badgeColor,
        modifier =
            Modifier
                .border(BorderStroke(1.dp, badgeColor.copy(alpha = 0.7f)), RoundedCornerShape(2.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

private enum class ActiveSheet {
    Actions,
    Emoji,
}

@Composable
private fun OriginalMessageSnippet(
    message: Message,
    ourNode: Node,
    onNavigateToOriginalMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val originalMessage = message.originalMessage
    if (originalMessage != null && originalMessage.packetId != 0) {
        val colorScheme = MaterialTheme.colorScheme
        val originalMessageNode = if (originalMessage.fromLocal) ourNode else originalMessage.node
        val quoteAccent =
            if (originalMessage.fromLocal) colorScheme.primary else Color(originalMessageNode.colors.second)
        val quoteSender =
            originalMessageNode.user.long_name.ifBlank {
                originalMessageNode.user.short_name.ifBlank { "???" }
            }

        Surface(
            modifier = modifier.fillMaxWidth().clickable { onNavigateToOriginalMessage(originalMessage.packetId) },
            contentColor = colorScheme.onSurfaceVariant,
            color = colorScheme.surfaceContainerHighest,
            shape = RectangleShape,
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            drawRect(
                                color = quoteAccent,
                                topLeft = Offset.Zero,
                                size = Size(2.dp.toPx(), size.height),
                            )
                        }
                        .padding(start = 10.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    MeshtasticIcons.FormatQuote,
                    contentDescription = stringResource(Res.string.reply),
                    modifier = Modifier.size(14.dp),
                    tint = quoteAccent,
                )
                Text(
                    text = quoteSender,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 110.dp),
                )
                Text(
                    text = originalMessage.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colorScheme.outlineVariant)
    }
}