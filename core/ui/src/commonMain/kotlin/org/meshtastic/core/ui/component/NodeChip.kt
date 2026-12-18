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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.meshtastic.core.model.Node
import org.meshtastic.core.ui.theme.AppTheme
import org.meshtastic.proto.EnvironmentMetrics
import org.meshtastic.proto.Paxcount
import org.meshtastic.proto.User

@Composable
fun NodeChip(modifier: Modifier = Modifier, node: Node, onClick: ((Node) -> Unit)? = null) {
    val colorScheme = MaterialTheme.colorScheme
    val (_, nodeColor) = node.colors
    val accentColor = if (node.isIgnored) colorScheme.outline else Color(nodeColor)
    val shortLabel = node.user.short_name.ifEmpty { "???" }.uppercase()

    val shape = RoundedCornerShape(3.dp)
    val colors =
        CardDefaults.cardColors(
            containerColor = colorScheme.surfaceContainerHigh,
            contentColor = colorScheme.onSurface,
        )
    val border =
        BorderStroke(
            width = 1.dp,
            color = if (onClick != null) colorScheme.outline else colorScheme.outlineVariant,
        )

    val content: @Composable () -> Unit = {
        Row(
            modifier =
                Modifier
                    .defaultMinSize(minWidth = 52.dp, minHeight = 26.dp)
                    .padding(horizontal = 7.dp, vertical = 4.dp)
                    .semantics { contentDescription = node.user.short_name.ifEmpty { "Node" } },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .background(accentColor, RoundedCornerShape(1.dp)),
            )
            Text(
                text = shortLabel,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = colorScheme.onSurface,
                textDecoration = TextDecoration.LineThrough.takeIf { node.isIgnored },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (onClick == null) {
        Card(modifier = modifier, shape = shape, colors = colors, border = border) { content() }
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = colors,
            border = border,
            onClick = { onClick(node) },
        ) {
            content()
        }
    }
}

@Suppress("MagicNumber")
@Preview
@Composable
fun NodeChipPreview() {
    val user = User(short_name = "JD", long_name = "John Doe")
    val node =
        Node(
            num = 13444,
            user = user,
            isIgnored = false,
            paxcounter = Paxcount(ble = 10, wifi = 5),
            environmentMetrics = EnvironmentMetrics(temperature = 25f, relative_humidity = 60f),
        )
    AppTheme { NodeChip(node = node) }
}