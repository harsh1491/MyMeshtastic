package org.meshtastic.app.gateway

import org.meshtastic.core.data.gateway.GatewayInterceptor
import org.meshtastic.core.model.DataPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.User

class GatewayInterceptorEngine : GatewayInterceptor {

    override fun processIncomingPacket(packet: DataPacket) {
        val text = packet.text.orEmpty()
        val sender = packet.from ?: "UNKNOWN"
        val rawTo = packet.to
        val destination = if (rawTo.isNullOrBlank() || rawTo == DataPacket.ID_BROADCAST) {
            "BROADCAST"
        } else {
            rawTo
        }
        val timestamp = System.currentTimeMillis()

        val radioMetrics = mutableMapOf<String, Any?>(
            "packet_id" to packet.id,
            "channel" to packet.channel,
            "hops_away" to packet.hopsAway,
            "snr_db" to packet.snr,
            "rssi_dbm" to packet.rssi,
        )

        when (packet.dataType) {
            // ── 1. SOLDIER POSITION & GPS METRICS (POSITION_APP) ──
            PortNum.POSITION_APP.value -> {
                val bytes = packet.bytes ?: return
                val position = try {
                    Position.ADAPTER.decode(bytes)
                } catch (_: Exception) {
                    null
                } ?: return

                val latI = position.latitude_i ?: 0
                val lngI = position.longitude_i ?: 0
                if (latI == 0 && lngI == 0) return // Skip invalid GPS locks

                val lat = latI / 10000000.0
                val lng = lngI / 10000000.0
                val alt = (position.altitude ?: 0).toDouble()

                val extra = radioMetrics + mapOf(
                    "altitude_m" to position.altitude,
                    "ground_speed_mps" to position.ground_speed,
                    "ground_track_deg" to position.ground_track,
                    "sats_in_view" to position.sats_in_view,
                    "pdop" to position.PDOP,
                    "hdop" to position.HDOP,
                    "precision_bits" to position.precision_bits,
                    "location_source" to position.location_source?.name,
                )

                MissionRecorderManager.logEvent(
                    category = "SOLDIER_POSITION_PING",
                    sourceId = sender,
                    destinationId = destination,
                    latitude = lat,
                    longitude = lng,
                    altitude = alt,
                    snr = packet.snr,
                    rssi = packet.rssi,
                    extraFields = extra,
                    payload = "POS_PING (alt=${position.altitude ?: 0}m, sats=${position.sats_in_view ?: 0})",
                    timestampMs = timestamp,
                )

                val event = TacticalEvent(
                    eventType = "SOLDIER_POSITION_PING",
                    senderId = sender,
                    timestampDevice = timestamp,
                    rawPayload = "POS_PING",
                    soldierLocation = SoldierLocation(
                        latitude = lat,
                        longitude = lng,
                        altitude = alt,
                    ),
                )
                TacticalBridge.sendEvent(event)
            }

            // ── 2. DEVICE HEALTH, BATTERY, POWER & ENVIRONMENT TELEMETRY (TELEMETRY_APP) ──
            PortNum.TELEMETRY_APP.value -> {
                val bytes = packet.bytes ?: return
                val telemetry = try {
                    Telemetry.ADAPTER.decode(bytes)
                } catch (_: Exception) {
                    null
                } ?: return

                val dev = telemetry.device_metrics
                val env = telemetry.environment_metrics
                val pwr = telemetry.power_metrics
                if (dev == null && env == null && pwr == null) return

                val battery = dev?.battery_level
                val extra = radioMetrics + mapOf(
                    "battery_level" to dev?.battery_level,
                    "voltage_v" to dev?.voltage,
                    "channel_utilization" to dev?.channel_utilization,
                    "air_util_tx" to dev?.air_util_tx,
                    "uptime_seconds" to dev?.uptime_seconds,
                    "temperature_c" to env?.temperature,
                    "relative_humidity_pct" to env?.relative_humidity,
                    "barometric_pressure_hpa" to env?.barometric_pressure,
                    "gas_resistance" to env?.gas_resistance,
                    "iaq" to env?.iaq,
                    "ch1_voltage_v" to pwr?.ch1_voltage,
                    "ch1_current_ma" to pwr?.ch1_current,
                    "ch2_voltage_v" to pwr?.ch2_voltage,
                    "ch2_current_ma" to pwr?.ch2_current,
                )

                val summaryParts = buildList {
                    if (battery != null) add("bat=$battery%")
                    if (dev?.voltage != null) add("volt=${"%.2f".format(dev.voltage)}V")
                    if (env?.temperature != null) add("temp=${"%.1f".format(env.temperature)}C")
                    if (env?.relative_humidity != null) add("hum=${"%.0f".format(env.relative_humidity)}%")
                }
                val payloadSummary = if (summaryParts.isNotEmpty()) {
                    "HEALTH_PING (${summaryParts.joinToString(", ")})"
                } else {
                    "HEALTH_PING"
                }

                MissionRecorderManager.logEvent(
                    category = "SOLDIER_HEALTH_PING",
                    sourceId = sender,
                    destinationId = destination,
                    batteryLevel = battery,
                    snr = packet.snr,
                    rssi = packet.rssi,
                    extraFields = extra,
                    payload = payloadSummary,
                    timestampMs = timestamp,
                )

                if (battery != null) {
                    val event = TacticalEvent(
                        eventType = "SOLDIER_HEALTH_PING",
                        senderId = sender,
                        timestampDevice = timestamp,
                        rawPayload = "HEALTH_PING",
                        soldierLocation = SoldierLocation(batteryLevel = battery),
                    )
                    TacticalBridge.sendEvent(event)
                }
            }

            // ── 3. NODE IDENTITY / LONG NAME BROADCASTS (NODEINFO_APP) ──
            PortNum.NODEINFO_APP.value -> {
                val bytes = packet.bytes ?: return
                val user = try {
                    User.ADAPTER.decode(bytes)
                } catch (_: Exception) {
                    null
                } ?: return

                val extra = radioMetrics + mapOf(
                    "long_name" to user.long_name,
                    "short_name" to user.short_name,
                    "hw_model" to user.hw_model.name,
                    "node_role" to user.role.name,
                )

                MissionRecorderManager.logEvent(
                    category = "NODE_INFO",
                    sourceId = sender,
                    destinationId = destination,
                    snr = packet.snr,
                    rssi = packet.rssi,
                    extraFields = extra,
                    payload = "NODE_INFO: ${user.long_name} (${user.short_name})",
                    timestampMs = timestamp,
                )
            }

            // ── 4. MESSAGES, ZONES, UNIT ROLES & COMMANDS (TEXT_MESSAGE_APP) ──
            PortNum.TEXT_MESSAGE_APP.value -> {
                var targetLoc: TargetLocation? = null

                val eventType = when {
                    // Zone Command: Z:lat,lng,radius,color
                    text.startsWith("Z:", ignoreCase = true) -> {
                        val parts = text.substringAfter(":").split(",")
                        targetLoc = TargetLocation(
                            latitude = parts.getOrNull(0)?.toDoubleOrNull(),
                            longitude = parts.getOrNull(1)?.toDoubleOrNull(),
                            radiusMeters = parts.getOrNull(2)?.toIntOrNull(),
                            color = parts.getOrNull(3),
                        )
                        "ZONE_UPDATE"
                    }

                    // Zone Delete: ZX:lat,lng
                    text.startsWith("ZX:", ignoreCase = true) -> {
                        val parts = text.substringAfter(":").split(",")
                        targetLoc = TargetLocation(
                            latitude = parts.getOrNull(0)?.toDoubleOrNull(),
                            longitude = parts.getOrNull(1)?.toDoubleOrNull(),
                        )
                        "ZONE_DELETE"
                    }

                    // Unit Type Role Update: UT:!nodeId,S/T/D/H
                    text.startsWith("UT:", ignoreCase = true) -> "UNIT_TYPE_UPDATE"

                    // Emergency Wipe
                    text.startsWith("WIPE:", ignoreCase = true) -> "KILL_COMM_WIPE"

                    // Interrogate Command or Standard C2 Chat
                    else -> if (text == "INTERROGATE") "INTERROGATION_BURST" else "C2_MESSAGE"
                }

                val extra = radioMetrics + mapOf(
                    "zone_radius_m" to targetLoc?.radiusMeters,
                    "zone_color" to targetLoc?.color,
                )

                MissionRecorderManager.logEvent(
                    category = eventType,
                    sourceId = sender,
                    destinationId = destination,
                    latitude = targetLoc?.latitude,
                    longitude = targetLoc?.longitude,
                    snr = packet.snr,
                    rssi = packet.rssi,
                    extraFields = extra,
                    payload = text,
                    timestampMs = timestamp,
                )

                val event = TacticalEvent(
                    eventType = eventType,
                    senderId = sender,
                    timestampDevice = timestamp,
                    rawPayload = text,
                    targetLocation = targetLoc,
                )
                TacticalBridge.sendEvent(event)
            }

            // ── 5. ANY OTHER MESH PACKET (WAYPOINTS, TRACEROUTE, NEIGHBOR INFO, ETC.) ──
            else -> {
                val portName = PortNum.fromValue(packet.dataType)?.name ?: "PORT_${packet.dataType}"
                MissionRecorderManager.logEvent(
                    category = portName,
                    sourceId = sender,
                    destinationId = destination,
                    snr = packet.snr,
                    rssi = packet.rssi,
                    extraFields = radioMetrics,
                    payload = text.ifBlank { portName },
                    timestampMs = timestamp,
                )
            }
        }
    }
}