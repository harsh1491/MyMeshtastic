package org.meshtastic.app.map

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.annotation.Single
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.MyLocation
import org.meshtastic.core.ui.util.MapViewProvider
import org.meshtastic.core.ui.util.AccessControlState
import org.meshtastic.core.ui.util.LocalAccessPermissions

enum class MapInteractionMode { NONE, DRAW_ZONE, DELETE_ZONE }
enum class OnlineLayerType { STREET, SATELLITE, TERRAIN, HYBRID }

private fun getOnlineStyleJson(layer: OnlineLayerType): String {
    return when (layer) {
        OnlineLayerType.STREET -> """
            {
              "version": 8,
              "sources": {
                "osm": {
                  "type": "raster",
                  "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
                  "tileSize": 256,
                  "attribution": "© OpenStreetMap contributors"
                }
              },
              "layers": [{ "id": "osm", "type": "raster", "source": "osm" }]
            }
        """.trimIndent()

        OnlineLayerType.SATELLITE -> """
            {
              "version": 8,
              "sources": {
                "sat": {
                  "type": "raster",
                  "tiles": [
                    "https://mt0.google.com/vt/lyrs=s&x={x}&y={y}&z={z}",
                    "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}",
                    "https://mt2.google.com/vt/lyrs=s&x={x}&y={y}&z={z}"
                  ],
                  "tileSize": 256,
                  "maxzoom": 20,
                  "attribution": "© Google"
                }
              },
              "layers": [{ "id": "sat", "type": "raster", "source": "sat" }]
            }
        """.trimIndent()

        OnlineLayerType.TERRAIN -> """
            {
              "version": 8,
              "sources": {
                "terrain": {
                  "type": "raster",
                  "tiles": [
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}"
                  ],
                  "tileSize": 256,
                  "attribution": "© Esri"
                }
              },
              "layers": [{ "id": "terrain", "type": "raster", "source": "terrain" }]
            }
        """.trimIndent()

        OnlineLayerType.HYBRID -> """
            {
              "version": 8,
              "sources": {
                "sat": {
                  "type": "raster",
                  "tiles": [
                    "https://mt0.google.com/vt/lyrs=s&x={x}&y={y}&z={z}",
                    "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}"
                  ],
                  "tileSize": 256,
                  "maxzoom": 20
                },
                "roads": {
                  "type": "raster",
                  "tiles": ["https://mt0.google.com/vt/lyrs=h&x={x}&y={y}&z={z}"],
                  "tileSize": 256,
                  "maxzoom": 20
                }
              },
              "layers": [
                { "id": "sat", "type": "raster", "source": "sat" },
                { "id": "roads", "type": "raster", "source": "roads" }
              ]
            }
        """.trimIndent()
    }
}

@Single
class FdroidMapViewProvider : MapViewProvider {
    @Composable
    override fun MapView(
        modifier: Modifier,
        navigateToNodeDetails: (Int) -> Unit,
        waypointId: Int?
    ) {
        val mapViewModel: MapViewModel = koinViewModel()
        val zoneViewModel: ZoneViewModel = koinViewModel()
        LaunchedEffect(waypointId) { mapViewModel.setWaypointId(waypointId) }

        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val coroutineScope = rememberCoroutineScope()
        val permissions = LocalAccessPermissions.current
        val currentPermissions by rememberUpdatedState(permissions)

        MapLibre.getInstance(context)

        // ── Persistent state (survives page switches) ──
        var savedZoom by rememberSaveable { mutableStateOf(17.0) }
        var savedLat by rememberSaveable { mutableStateOf<Double?>(null) }
        var savedLon by rememberSaveable { mutableStateOf<Double?>(null) }
        var hasMovedToLocation by rememberSaveable { mutableStateOf(false) }

        // ── Ephemeral state ──
        var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
        var interactionMode by remember { mutableStateOf(MapInteractionMode.NONE) }
        var showColorPicker by remember { mutableStateOf(false) }
        var pendingZoneCenter by remember { mutableStateOf<LatLng?>(null) }
        var pendingZoneRadius by remember { mutableStateOf(0.0) }
        var showDeleteConfirm by remember { mutableStateOf(false) }
        var zoneToDelete by remember { mutableStateOf<MapZone?>(null) }
        var styleLoaded by remember { mutableStateOf(false) }
        var isDrawingZone by remember { mutableStateOf(false) }
        var zoneTouchHandler by remember { mutableStateOf<ZoneTouchHandler?>(null) }

        // Quick Message & action menu state
        var selectedRemoteNodeId by remember { mutableStateOf<String?>(null) }
        var selectedRemoteNodeName by remember { mutableStateOf("") }
        var quickMessageText by remember { mutableStateOf("") }
        var showActionMenu by remember { mutableStateOf(false) }
        var isInterrogationDialog by remember { mutableStateOf(false) }
        var showKillConfirmDialog by remember { mutableStateOf(false) }

        LaunchedEffect(permissions.canManageZones, permissions.canInteractWithNodes, permissions.canRemoteWipe) {
            if (!permissions.canManageZones) {
                if (interactionMode != MapInteractionMode.NONE) {
                    interactionMode = MapInteractionMode.NONE
                }
                mapLibreMap?.let { MapLibreHelper.clearPreviewZone(it) }
                isDrawingZone = false
                showColorPicker = false
                showDeleteConfirm = false
                pendingZoneCenter = null
                zoneToDelete = null
            }
            if (!permissions.canInteractWithNodes) {
                showActionMenu = false
                showKillConfirmDialog = false
                selectedRemoteNodeId = null
                quickMessageText = ""
            }
            if (!permissions.canRemoteWipe) {
                showKillConfirmDialog = false
            }
        }

        // Memory for entry/exit detection
        val previousZonePresence = remember { mutableMapOf<String, Set<String>>() }
        var isFirstZoneCheck by remember { mutableStateOf(true) }

        val zones by zoneViewModel.zones.collectAsStateWithLifecycle()
        val nodes by mapViewModel.nodes.collectAsStateWithLifecycle()
        val liveDroneTarget by mapViewModel.droneTarget.collectAsStateWithLifecycle()
        val liveRfThreat by mapViewModel.rfThreatZone.collectAsStateWithLifecycle()

        var useOfflineMap by rememberSaveable { mutableStateOf(true) }
        var onlineLayer by rememberSaveable { mutableStateOf(OnlineLayerType.SATELLITE) }
        // Default to Satellite view when offline map opens
        var offlineLayerIsSatellite by rememberSaveable { mutableStateOf(true) }
        var showLayerPicker by remember { mutableStateOf(false) }

        var showFolderAccessPrompt by remember { mutableStateOf(false) }
        var lastLoadedFilePath by remember { mutableStateOf<String?>(null) }
        var lastAllFilesAccess by remember { mutableStateOf(hasAllFilesAccess()) }
        var storageAccessRevision by remember { mutableIntStateOf(0) }

        val currentUseOfflineMap by rememberUpdatedState(useOfflineMap)
        val currentLastLoadedPath by rememberUpdatedState(lastLoadedFilePath)

        // 1. Draw zone circles ONLY when zones list or map style changes
        LaunchedEffect(zones, styleLoaded, mapLibreMap) {
            if (!styleLoaded) return@LaunchedEffect
            val map = mapLibreMap ?: return@LaunchedEffect
            MapLibreHelper.updateZoneLayers(map, zones)
        }

        // 2. Check zone entry/exit and update counts ONLY if zones exist
        LaunchedEffect(zones, nodes, styleLoaded) {
            if (!styleLoaded || zones.isEmpty()) return@LaunchedEffect

            val zoneCounts = mutableMapOf<String, Int>()
            val TIMEOUT_SECONDS = 120
            val currentTimeSecs = System.currentTimeMillis() / 1000

            val validNodes = nodes.filter { node ->
                val lastHeardSecs = node.lastHeard?.toLong() ?: 0L
                val isOnline = (currentTimeSecs - lastHeardSecs) <= TIMEOUT_SECONDS
                node.validPosition != null && isOnline
            }

            val currentZonePresence = mutableMapOf<String, Set<String>>()

            for (zone in zones) {
                val nodesInsideThisZone = mutableSetOf<String>()
                for (node in validNodes) {
                    val distance = MapLibreHelper.calculateDistance(
                        lat1 = zone.centerLat,
                        lon1 = zone.centerLon,
                        lat2 = node.latitude,
                        lon2 = node.longitude
                    )
                    if (distance <= zone.radiusMeters) {
                        val nodeName = node.user?.short_name ?: node.num.toString()
                        nodesInsideThisZone.add(nodeName)
                    }
                }

                currentZonePresence[zone.id] = nodesInsideThisZone
                zoneCounts[zone.id] = nodesInsideThisZone.size

                if (!isFirstZoneCheck) {
                    val previousNodes = previousZonePresence[zone.id] ?: emptySet()
                    val entered = nodesInsideThisZone - previousNodes
                    val exited = previousNodes - nodesInsideThisZone

                    entered.forEach { nodeName ->
                        android.widget.Toast.makeText(
                            context,
                            "⚠️ $nodeName ENTERED Zone",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }

                    exited.forEach { nodeName ->
                        android.widget.Toast.makeText(
                            context,
                            "ℹ️ $nodeName EXITED Zone",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            isFirstZoneCheck = false
            previousZonePresence.clear()
            previousZonePresence.putAll(currentZonePresence)

            mapLibreMap?.let { map ->
                MapLibreHelper.updateZoneCountLabels(map, zones, zoneCounts, context)
            }
        }

        // ── Update node markers ──
        val battlefieldVm: org.meshtastic.app.battlefield.BattlefieldViewModel =
            remember { org.koin.core.context.GlobalContext.get().get() }
        val nodeUnitTypes by battlefieldVm.nodeUnitTypes.collectAsStateWithLifecycle()
        val myUnitType by battlefieldVm.unitType.collectAsStateWithLifecycle()

        LaunchedEffect(nodes, styleLoaded, mapLibreMap, nodeUnitTypes, myUnitType) {
            if (!styleLoaded) return@LaunchedEffect
            val map = mapLibreMap ?: return@LaunchedEffect

            delay(1000)

            val myNodeNum = mapViewModel.myNodeInfo.value?.myNodeNum
            if (myNodeNum != null) {
                battlefieldVm.setMyNodeId(myNodeNum.toString())
            }

            val markerData = mutableListOf<NodeMarkerData>()
            val TIMEOUT_SECONDS = 120
            val currentTimeSecs = System.currentTimeMillis() / 1000

            nodes.filter { node ->
                node.validPosition != null && node.num != myNodeNum
            }.forEach { node ->
                val lastHeardSecs = node.lastHeard?.toLong() ?: 0L
                val isStale = (currentTimeSecs - lastHeardSecs) > TIMEOUT_SECONDS
                val resolvedLongName = node.user?.long_name?.takeIf { it.isNotBlank() }
                    ?: node.user?.short_name?.takeIf { it.isNotBlank() }
                    ?: node.num.toString()

                markerData.add(
                    NodeMarkerData(
                        id = node.num.toString(),
                        lat = node.latitude,
                        lon = node.longitude,
                        longName = resolvedLongName,
                        shortName = node.user?.short_name ?: "?",
                        isStale = isStale
                    )
                )
            }

            if (myNodeNum != null) {
                val myNode = nodes.firstOrNull { it.num == myNodeNum }
                val myLoraLocation = if (myNode?.validPosition != null) {
                    Pair(myNode.latitude, myNode.longitude)
                } else null

                val lat: Double?
                val lon: Double?

                if (myLoraLocation != null) {
                    lat = myLoraLocation.first
                    lon = myLoraLocation.second
                } else {
                    val cached = getPhoneLocation(context)
                    val location = cached ?: requestFreshLocation(context)
                    lat = location?.latitude
                    lon = location?.longitude
                }

                if (lat != null && lon != null) {
                    val myLongName = myNode?.user?.long_name?.takeIf { it.isNotBlank() }
                        ?: myNode?.user?.short_name?.takeIf { it.isNotBlank() }
                        ?: "Me"

                    markerData.add(
                        NodeMarkerData(
                            id = myNodeNum.toString(),
                            lat = lat,
                            lon = lon,
                            longName = myLongName,
                            shortName = myNode?.user?.short_name ?: "Me",
                            isStale = false
                        )
                    )
                }
            }

            MapLibreHelper.updateNodeMarkers(
                map = map,
                nodes = markerData,
                context = context,
                myNodeId = myNodeNum?.toString() ?: "",
                getUnitType = { nodeId -> battlefieldVm.getUnitTypeForNode(nodeId) }
            )
        }

        // One-time GPS acquisition on first load
        LaunchedEffect(styleLoaded) {
            mapViewModel.clearDroneTarget()
            if (!styleLoaded) return@LaunchedEffect

            val cachedLoc = getPhoneLocation(context)
            val myNodeNum = mapViewModel.myNodeInfo.value?.myNodeNum
            val TIMEOUT_SECONDS = 120
            val currentTimeSecs = System.currentTimeMillis() / 1000

            fun buildInitialMarkers(fallbackLat: Double, fallbackLon: Double): List<NodeMarkerData> {
                val currentNodes = mapViewModel.nodes.value
                val list = mutableListOf<NodeMarkerData>()

                currentNodes.filter { node ->
                    node.validPosition != null && node.num != myNodeNum
                }.forEach { node ->
                    val lastHeardSecs = node.lastHeard?.toLong() ?: 0L
                    val isStale = (currentTimeSecs - lastHeardSecs) > TIMEOUT_SECONDS
                    val resolvedLongName = node.user?.long_name?.takeIf { it.isNotBlank() }
                        ?: node.user?.short_name?.takeIf { it.isNotBlank() }
                        ?: node.num.toString()

                    list.add(
                        NodeMarkerData(
                            id = node.num.toString(),
                            lat = node.latitude,
                            lon = node.longitude,
                            longName = resolvedLongName,
                            shortName = node.user?.short_name ?: "?",
                            isStale = isStale
                        )
                    )
                }

                val myNode = currentNodes.firstOrNull { it.num == myNodeNum }
                val myLat = myNode?.takeIf { it.validPosition != null }?.latitude ?: fallbackLat
                val myLon = myNode?.takeIf { it.validPosition != null }?.longitude ?: fallbackLon
                val myLongName = myNode?.user?.long_name?.takeIf { it.isNotBlank() }
                    ?: myNode?.user?.short_name?.takeIf { it.isNotBlank() }
                    ?: "Me"

                list.add(
                    NodeMarkerData(
                        id = myNodeNum.toString(),
                        lat = myLat,
                        lon = myLon,
                        longName = myLongName,
                        shortName = myNode?.user?.short_name ?: "Me",
                        isStale = false
                    )
                )
                return list
            }

            if (cachedLoc != null && myNodeNum != null) {
                val map = mapLibreMap ?: return@LaunchedEffect
                battlefieldVm.setMyNodeId(myNodeNum.toString())
                MapLibreHelper.updateNodeMarkers(
                    map = map,
                    nodes = buildInitialMarkers(cachedLoc.latitude, cachedLoc.longitude),
                    context = context,
                    myNodeId = myNodeNum.toString(),
                    getUnitType = { nodeId -> battlefieldVm.getUnitTypeForNode(nodeId) }
                )
            }

            delay(500)
            val freshLoc = requestFreshLocation(context)
            if (freshLoc != null && myNodeNum != null) {
                val map = mapLibreMap ?: return@LaunchedEffect
                battlefieldVm.setMyNodeId(myNodeNum.toString())
                MapLibreHelper.updateNodeMarkers(
                    map = map,
                    nodes = buildInitialMarkers(freshLoc.latitude, freshLoc.longitude),
                    context = context,
                    myNodeId = myNodeNum.toString(),
                    getUnitType = { nodeId -> battlefieldVm.getUnitTypeForNode(nodeId) }
                )
            }
        }

        // ── Auto move to my location once ──
        LaunchedEffect(styleLoaded) {
            if (styleLoaded && !hasMovedToLocation) {
                val map = mapLibreMap ?: return@LaunchedEffect
                delay(1000)

                val myNodeNum = mapViewModel.myNodeInfo.value?.myNodeNum
                if (myNodeNum != null) {
                    battlefieldVm.setMyNodeId(myNodeNum.toString())
                }

                val loc = getPhoneLocation(context)
                if (loc != null) {
                    map.moveCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(loc.latitude, loc.longitude), 17.0
                        )
                    )
                    savedLat = loc.latitude
                    savedLon = loc.longitude
                    savedZoom = 17.0
                    hasMovedToLocation = true
                } else {
                    val lat = savedLat ?: 20.5937
                    val lon = savedLon ?: 78.9629
                    val zoom = if (savedLat != null) savedZoom else 5.0
                    map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), zoom))
                }
            }
        }

        val mapView = remember { MapView(context) }

        // ── Lifecycle + save camera on pause + re-check folder permission on resume ──
        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> {
                        mapView.onResume()
                        val accessNow = hasAllFilesAccess()
                        if (accessNow) showFolderAccessPrompt = false
                        if (accessNow != lastAllFilesAccess || (currentUseOfflineMap && currentLastLoadedPath == null)) {
                            lastAllFilesAccess = accessNow
                            storageAccessRevision++
                        }
                    }
                    Lifecycle.Event.ON_PAUSE -> {
                        mapLibreMap?.cameraPosition?.let { pos ->
                            savedLat = pos.target?.latitude
                            savedLon = pos.target?.longitude
                            savedZoom = pos.zoom
                        }
                        mapView.onPause()
                    }
                    Lifecycle.Event.ON_STOP -> mapView.onStop()
                    Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                    else -> {}
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                mapViewModel.clearDroneTarget()
            }
        }

        // Single style-loading path (runs once MapLibre is ready, and whenever mode/layer/source changes)
        // Always checks normal File Manager folders first, then package folder automatically
        LaunchedEffect(mapLibreMap, useOfflineMap, onlineLayer, offlineLayerIsSatellite, storageAccessRevision) {
            val map = mapLibreMap ?: return@LaunchedEffect

            val styleJson = if (useOfflineMap) {
                val (satLookup, streetLookup) = withContext(Dispatchers.IO) {
                    Pair(
                        resolveOfflineMapFile(context, "india_satellite.mbtiles", OfflineMapSource.AUTO),
                        resolveOfflineMapFile(context, "india.mbtiles", OfflineMapSource.AUTO),
                    )
                }

                // Bail out if MapLibre instance changed while scanning storage
                if (mapLibreMap !== map) return@LaunchedEffect

                val satelliteFile = satLookup.file
                val streetFile = streetLookup.file

                if (offlineLayerIsSatellite) {
                    if (satelliteFile != null) {
                        lastLoadedFilePath = satelliteFile.absolutePath
                        showFolderAccessPrompt = false
                        MapStyleProvider.getSatelliteOfflineStyleJson(
                            satellitePath = satelliteFile.absolutePath,
                            vectorPath = streetFile?.absolutePath,
                        )
                    } else {
                        val reason = when {
                            satLookup.blockedByPermission ->
                                "Allow file access to load offline satellite map."
                            satLookup.hadInvalidFile ->
                                "india_satellite.mbtiles is corrupt or incomplete."
                            else ->
                                "india_satellite.mbtiles not found."
                        }
                        if (streetFile != null) {
                            lastLoadedFilePath = streetFile.absolutePath
                            showFolderAccessPrompt = satLookup.blockedByPermission
                            android.widget.Toast.makeText(
                                context,
                                "$reason Falling back to Street view.",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                            MapStyleProvider.getOfflineStyleJson(streetFile.absolutePath)
                        } else {
                            lastLoadedFilePath = null
                            showFolderAccessPrompt = satLookup.blockedByPermission || streetLookup.blockedByPermission
                            android.widget.Toast.makeText(
                                context,
                                "$reason Falling back to online map.",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                            getOnlineStyleJson(OnlineLayerType.STREET)
                        }
                    }
                } else {
                    if (streetFile != null) {
                        lastLoadedFilePath = streetFile.absolutePath
                        showFolderAccessPrompt = false
                        MapStyleProvider.getOfflineStyleJson(streetFile.absolutePath)
                    } else {
                        lastLoadedFilePath = null
                        val reason = when {
                            streetLookup.blockedByPermission ->
                                "Allow file access to load offline street map."
                            streetLookup.hadInvalidFile ->
                                "india.mbtiles is corrupt or incomplete."
                            else ->
                                "india.mbtiles not found."
                        }
                        showFolderAccessPrompt = streetLookup.blockedByPermission
                        android.widget.Toast.makeText(
                            context,
                            "$reason Falling back to online map.",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                        getOnlineStyleJson(OnlineLayerType.STREET)
                    }
                }
            } else {
                showFolderAccessPrompt = false
                getOnlineStyleJson(onlineLayer)
            }

            styleLoaded = false
            runCatching {
                map.setStyle(Style.Builder().fromJson(styleJson)) { _ ->
                    styleLoaded = true
                    enableLocationComponent(map, context)
                }
            }.onFailure { e ->
                android.util.Log.e("MapLibre", "Style load error: ${e.message}", e)
                android.widget.Toast.makeText(
                    context,
                    "Unable to load selected map style.",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }

        Box(modifier = modifier.fillMaxSize()) {

            AndroidView(
                factory = {
                    mapView.apply {
                        getMapAsync { map ->
                            // Move MapLibre compass to top-left so it doesn't sit behind Offline/Online buttons
                            val density = context.resources.displayMetrics.density
                            runCatching {
                                map.uiSettings.apply {
                                    isCompassEnabled = true
                                    compassGravity = Gravity.TOP or Gravity.START
                                    setCompassMargins(
                                        (12 * density).toInt(),
                                        (12 * density).toInt(),
                                        0,
                                        0,
                                    )
                                }
                            }

                            // Setting mapLibreMap triggers the LaunchedEffect style loader once
                            mapLibreMap = map

                            // Restore saved camera position
                            val restoredLat = savedLat
                            val restoredLon = savedLon
                            if (restoredLat != null && restoredLon != null) {
                                map.moveCamera(
                                    CameraUpdateFactory.newLatLngZoom(
                                        LatLng(restoredLat, restoredLon), savedZoom
                                    )
                                )
                            }

                            // Save camera on every move
                            map.addOnCameraMoveListener {
                                map.cameraPosition.target?.let { target ->
                                    savedLat = target.latitude
                                    savedLon = target.longitude
                                    savedZoom = map.cameraPosition.zoom
                                }
                            }

                            // Marker Click Listener for Action Selection Menu
                            map.setOnMarkerClickListener { marker ->
                                if (!currentPermissions.canInteractWithNodes) {
                                    return@setOnMarkerClickListener true
                                }
                                val nodeId = marker.snippet?.replace("Node: ", "") ?: return@setOnMarkerClickListener false
                                val myNodeNum = mapViewModel.myNodeInfo.value?.myNodeNum?.toString()

                                if (nodeId != myNodeNum) {
                                    selectedRemoteNodeId = nodeId
                                    selectedRemoteNodeName = marker.title ?: "Unknown Unit"
                                    quickMessageText = ""
                                    showActionMenu = true
                                    true
                                } else {
                                    false
                                }
                            }

                            // Click listener for DELETE mode
                            map.addOnMapClickListener { latLng ->
                                if (!currentPermissions.canManageZones) return@addOnMapClickListener false
                                when (interactionMode) {
                                    MapInteractionMode.DELETE_ZONE -> {
                                        val zone = zoneViewModel.getLocalZoneAtPoint(
                                            latLng.latitude, latLng.longitude
                                        )
                                        if (zone != null) {
                                            zoneToDelete = zone
                                            showDeleteConfirm = true
                                        } else {
                                            val remoteZone = zoneViewModel.getZoneAtPoint(
                                                latLng.latitude, latLng.longitude
                                            )
                                            if (remoteZone != null) {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "You can only delete zones you created",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            }

                            // Zone touch handler
                            val handler = ZoneTouchHandler(
                                mapView = this,
                                map = map,
                                onDrawing = { lat, lon, radius ->
                                    isDrawingZone = true
                                    MapLibreHelper.drawPreviewZone(map, lat, lon, radius)
                                },
                                onZoneReady = { lat, lon, radius ->
                                    MapLibreHelper.clearPreviewZone(map)
                                    isDrawingZone = false
                                    pendingZoneCenter = LatLng(lat, lon)
                                    pendingZoneRadius = radius
                                    showColorPicker = true
                                },
                                onCancelled = {
                                    MapLibreHelper.clearPreviewZone(map)
                                    isDrawingZone = false
                                }
                            )
                            zoneTouchHandler = handler
                        }

                        // Touch interceptor for DRAW mode
                        setOnTouchListener { _, event ->
                            if (currentPermissions.canManageZones && interactionMode == MapInteractionMode.DRAW_ZONE) {
                                zoneTouchHandler?.onTouch(event) ?: false
                            } else {
                                false
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // ── Top Right: Map mode + Layers button ──
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Offline / Online toggle
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Offline",
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .background(
                                color = if (useOfflineMap) Color(0xFF388E3C) else Color(0x66388E3C),
                                shape = CircleShape
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .clickable { useOfflineMap = true }
                    )
                    Text(
                        text = "Online",
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .background(
                                color = if (!useOfflineMap) Color(0xFF1976D2) else Color(0x661976D2),
                                shape = CircleShape
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .clickable { useOfflineMap = false }
                    )
                }

                // Layers button — visible in both modes
                FloatingActionButton(
                    onClick = { showLayerPicker = !showLayerPicker },
                    shape = CircleShape,
                    containerColor = Color(0xFF1976D2),
                    modifier = Modifier.size(40.dp)
                ) {
                    Text("⊞", fontSize = 18.sp, color = Color.White)
                }

                // Layer picker popup
                // Layer picker popup
                if (showLayerPicker) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF1E1E1E),
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .width(170.dp)
                            .padding(end = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "MAP LAYERS",
                                color = Color(0xFF90CAF9),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )

                            if (useOfflineMap) {
                                listOf(
                                    true to "🛰 Satellite",
                                    false to "🗺 Street",
                                ).forEach { (isSat, label) ->
                                    val isSelected = offlineLayerIsSatellite == isSat
                                    TextButton(
                                        onClick = {
                                            offlineLayerIsSatellite = isSat
                                            showLayerPicker = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) Color(0xFF90CAF9) else Color.White,
                                                fontSize = 13.sp
                                            )
                                            if (isSelected) {
                                                Text("✓", color = Color(0xFF90CAF9), fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                            } else {
                                listOf(
                                    OnlineLayerType.STREET to "🗺 Street",
                                    OnlineLayerType.SATELLITE to "🛰 Satellite",
                                    OnlineLayerType.TERRAIN to "⛰ Terrain",
                                    OnlineLayerType.HYBRID to "🔀 Hybrid",
                                ).forEach { (type, label) ->
                                    val isSelected = onlineLayer == type
                                    TextButton(
                                        onClick = {
                                            onlineLayer = type
                                            showLayerPicker = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) Color(0xFF90CAF9) else Color.White,
                                                fontSize = 13.sp
                                            )
                                            if (isSelected) {
                                                Text("✓", color = Color(0xFF90CAF9), fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Bottom Right: Zoom + Location buttons ──
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                FloatingActionButton(
                    onClick = { mapLibreMap?.animateCamera(CameraUpdateFactory.zoomIn()) },
                    shape = CircleShape,
                    containerColor = Color.White
                ) {
                    Text("+", fontSize = 24.sp, color = Color(0xFF1E88E5))
                }

                FloatingActionButton(
                    onClick = { mapLibreMap?.animateCamera(CameraUpdateFactory.zoomOut()) },
                    shape = CircleShape,
                    containerColor = Color.White
                ) {
                    Text("−", fontSize = 24.sp, color = Color(0xFF1E88E5))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(
                            id = org.meshtastic.app.R.drawable.company_logo
                        ),
                        contentDescription = "Company Logo",
                        modifier = Modifier.height(56.dp)
                    )

                    FloatingActionButton(
                        onClick = {
                            val map = mapLibreMap ?: return@FloatingActionButton
                            val myNodeNum = mapViewModel.myNodeInfo.value?.myNodeNum
                            val myNode = mapViewModel.nodes.value.firstOrNull { it.num == myNodeNum }

                            val lat: Double?
                            val lon: Double?

                            if (myNode?.validPosition != null) {
                                lat = myNode.latitude
                                lon = myNode.longitude
                            } else {
                                val loc = getPhoneLocation(context)
                                lat = loc?.latitude
                                lon = loc?.longitude
                            }

                            if (lat != null && lon != null) {
                                map.animateCamera(
                                    CameraUpdateFactory.newLatLngZoom(
                                        LatLng(lat, lon), 17.0
                                    )
                                )
                                savedLat = lat
                                savedLon = lon
                                savedZoom = 17.0
                            }
                        },
                        shape = CircleShape,
                        containerColor = Color.White
                    ) {
                        Icon(
                            imageVector = MeshtasticIcons.MyLocation,
                            contentDescription = "My Location",
                            tint = Color(0xFF1E88E5)
                        )
                    }
                }
            }

            // ── Bottom Left: Zone buttons ──
            if (permissions.canManageZones) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FloatingActionButton(
                        onClick = {
                            interactionMode =
                                if (interactionMode == MapInteractionMode.DELETE_ZONE)
                                    MapInteractionMode.NONE
                                else MapInteractionMode.DELETE_ZONE
                        },
                        shape = CircleShape,
                        containerColor = if (interactionMode == MapInteractionMode.DELETE_ZONE)
                            Color(0xFFE53935) else Color.White
                    ) {
                        Text("🗑", fontSize = 20.sp)
                    }

                    FloatingActionButton(
                        onClick = {
                            interactionMode =
                                if (interactionMode == MapInteractionMode.DRAW_ZONE)
                                    MapInteractionMode.NONE
                                else MapInteractionMode.DRAW_ZONE
                        },
                        shape = CircleShape,
                        containerColor = if (interactionMode == MapInteractionMode.DRAW_ZONE)
                            Color(0xFF43A047) else Color.White
                    ) {
                        Text(
                            "⬤",
                            fontSize = 20.sp,
                            color = if (interactionMode == MapInteractionMode.DRAW_ZONE)
                                Color.White else Color(0xFF43A047)
                        )
                    }
                }
            }

            // ── Mode indicator banner ──

            // ── Shown only when offline map reading is blocked by missing file access ──
            if (useOfflineMap && showFolderAccessPrompt) {
                Button(
                    onClick = { openAllFilesAccessSettings(context) },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF388E3C)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 80.dp)
                ) {
                    Text(
                        text = "Allow file access",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }


            if (permissions.canManageZones && interactionMode != MapInteractionMode.NONE) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 72.dp)
                        .background(
                            color = if (interactionMode == MapInteractionMode.DRAW_ZONE)
                                Color(0xFF43A047) else Color(0xFFE53935),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (interactionMode == MapInteractionMode.DRAW_ZONE)
                            "Press and drag to draw zone"
                        else "Tap a zone to delete it",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // ── Color Picker Dialog ──
        if (showColorPicker && permissions.canManageZones) {
            AlertDialog(
                onDismissRequest = { showColorPicker = false },
                title = { Text("Choose Zone Color") },
                text = {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ZoneColor.entries.forEach { color ->
                            val bgColor = when (color) {
                                ZoneColor.RED -> Color(0xFFE53935)
                                ZoneColor.YELLOW -> Color(0xFFFDD835)
                                ZoneColor.GREEN -> Color(0xFF43A047)
                            }
                            Button(
                                onClick = {
                                    if (!AccessControlState.permissions.canManageZones) {
                                        showColorPicker = false
                                        return@Button
                                    }
                                    pendingZoneCenter?.let { center ->
                                        val newZone = MapZone(
                                            centerLat = center.latitude,
                                            centerLon = center.longitude,
                                            radiusMeters = pendingZoneRadius,
                                            color = color
                                        )
                                        zoneViewModel.addZone(newZone)
                                        mapViewModel.sendZone(newZone)
                                    }
                                    showColorPicker = false
                                    interactionMode = MapInteractionMode.NONE
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = bgColor)
                            ) {
                                Text(color.name, color = Color.White)
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showColorPicker = false }) { Text("Cancel") }
                }
            )
        }

        // ── Delete Confirmation Dialog ──
    if (showDeleteConfirm && permissions.canManageZones) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text("Delete Zone?") },
                text = { Text("Are you sure you want to delete this zone?") },
                confirmButton = {
                    Button(
                        onClick = {
                            if (!AccessControlState.permissions.canManageZones) {
                                showDeleteConfirm = false
                                zoneToDelete = null
                                return@Button
                            }
                            val zone = zoneToDelete
                            if (zone != null) {
                                zoneViewModel.deleteZone(zone.id)
                                mapViewModel.sendZoneDelete(zone)
                            }
                            showDeleteConfirm = false
                            zoneToDelete = null
                            interactionMode = MapInteractionMode.NONE
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFE53935)
                        )
                    ) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showDeleteConfirm = false
                        zoneToDelete = null
                    }) { Text("Cancel") }
                }
            )
        }

        // ── Tactical Action Selection Menu ──
    if (showActionMenu && selectedRemoteNodeId != null && permissions.canInteractWithNodes) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = {
                    showActionMenu = false
                    selectedRemoteNodeId = null
                }
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFF121A16),
                    border = BorderStroke(1.dp, Color(0xFF4CAF50)),
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "TACTICAL INTERACTION: $selectedRemoteNodeName",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFF4CAF50),
                            letterSpacing = 1.sp
                        )

                        HorizontalDivider(color = Color(0xFF2E4035), thickness = 1.dp)

                        if (permissions.canSendQuickDmAndInterrogate) {
                            Button(
                                onClick = {
                                    isInterrogationDialog = false
                                    showActionMenu = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F)),
                                shape = RoundedCornerShape(2.dp)
                            ) {
                                Text("1. MESSAGE UNIT", fontWeight = FontWeight.Bold, color = Color.White)
                            }

                            Button(
                                onClick = {
                                    val targetId = selectedRemoteNodeId
                                    if (targetId != null) {
                                        coroutineScope.launch {
                                            repeat(5) { burstIndex ->
                                                if (!AccessControlState.permissions.canSendQuickDmAndInterrogate) {
                                                    return@launch
                                                }
                                                mapViewModel.sendDirectMessage(targetId, "INTERROGATE")
                                                android.util.Log.d(
                                                    "TacticalC2",
                                                    "Burst payload [${burstIndex + 1}/5] pushed to radio stack.",
                                                )
                                                delay(3000)
                                            }
                                            android.util.Log.i(
                                                "TacticalC2",
                                                "Completed 5-sequence Interrogation burst transmission to node: $targetId",
                                            )
                                        }

                                        android.widget.Toast.makeText(
                                            context,
                                            "Sending 5x Interrogation Command",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }

                                    showActionMenu = false
                                    selectedRemoteNodeId = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B0000)),
                                shape = RoundedCornerShape(2.dp)
                            ) {
                                Text("2. INTERROGATE UNIT", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }

                        if (permissions.canRemoteWipe) {
                            Button(
                                onClick = {
                                    showActionMenu = false
                                    showKillConfirmDialog = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                shape = RoundedCornerShape(2.dp)
                            ) {
                                Text("3. KILL COMM. UNIT", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }

                        TextButton(
                            onClick = {
                                showActionMenu = false
                                selectedRemoteNodeId = null
                            }
                        ) {
                            Text("ABORT OPERATION", color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // ── Unified Tactical Dialog Engine ──
        val activeTargetId = selectedRemoteNodeId
        if (activeTargetId != null && !showActionMenu && permissions.canSendQuickDmAndInterrogate) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { selectedRemoteNodeId = null }) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFF121A16),
                    border = BorderStroke(1.dp, Color(0xFF4CAF50)),
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (isInterrogationDialog) "INTERROGATION LINK: $selectedRemoteNodeName" else "COMMS LINK: $selectedRemoteNodeName",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFF4CAF50),
                            letterSpacing = 1.sp
                        )

                        HorizontalDivider(color = Color(0xFF2E4035), thickness = 1.dp)

                        if (!isInterrogationDialog) {
                            Text(
                                text = "QUICK TRANSMIT STATUS:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFA0B2A6),
                                letterSpacing = 0.5.sp
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            mapViewModel.sendDirectMessage(activeTargetId, "Need Assistance!")
                                            selectedRemoteNodeId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B0000)),
                                        shape = RoundedCornerShape(2.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) {
                                        Text("NEED ASSIST", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }

                                    Button(
                                        onClick = {
                                            mapViewModel.sendDirectMessage(activeTargetId, "Area Clear.")
                                            selectedRemoteNodeId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20)),
                                        shape = RoundedCornerShape(2.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) {
                                        Text("AREA CLEAR", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            mapViewModel.sendDirectMessage(activeTargetId, "Moving to Position.")
                                            selectedRemoteNodeId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F)),
                                        shape = RoundedCornerShape(2.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) {
                                        Text("MOVING TO POS", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }

                                    Button(
                                        onClick = {
                                            mapViewModel.sendDirectMessage(activeTargetId, "Target Spotted!")
                                            selectedRemoteNodeId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF57F17)),
                                        shape = RoundedCornerShape(2.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) {
                                        Text("TARGET SPOTTED", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }

                            Text(
                                text = "CUSTOM TRANSMISSION:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFA0B2A6),
                                modifier = Modifier.padding(top = 4.dp),
                                letterSpacing = 0.5.sp
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = quickMessageText,
                                    onValueChange = { quickMessageText = it },
                                    placeholder = { Text("Enter payload...", color = Color(0xFF5A7062)) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    shape = RoundedCornerShape(2.dp),
                                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color(0xFFE0E0E0),
                                        unfocusedTextColor = Color(0xFFE0E0E0),
                                        focusedBorderColor = Color(0xFF4CAF50),
                                        unfocusedBorderColor = Color(0xFF2E4035),
                                        cursorColor = Color(0xFF4CAF50),
                                        focusedContainerColor = Color(0xFF0A0F0D),
                                        unfocusedContainerColor = Color(0xFF0A0F0D)
                                    )
                                )

                                Button(
                                    onClick = {
                                        if (quickMessageText.isNotBlank()) {
                                            mapViewModel.sendDirectMessage(activeTargetId, quickMessageText)
                                            quickMessageText = ""
                                            selectedRemoteNodeId = null
                                        }
                                    },
                                    shape = RoundedCornerShape(2.dp),
                                    modifier = Modifier.size(52.dp),
                                    contentPadding = PaddingValues(0.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                                ) {
                                    Text("SEND", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
                            }
                        } else {
                            Text(
                                text = "INTERROGATION:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE53935),
                                modifier = Modifier.padding(top = 4.dp),
                                letterSpacing = 0.5.sp
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            mapViewModel.sendDirectMessage(activeTargetId, "AUTHENTICATE: FALCON-6")
                                            selectedRemoteNodeId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A237E)),
                                        shape = RoundedCornerShape(2.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) {
                                        Text("CHALLENGE: FALCON", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }

                                    Button(
                                        onClick = {
                                            mapViewModel.sendDirectMessage(activeTargetId, "STATUS CHECK: VIPER")
                                            selectedRemoteNodeId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A237E)),
                                        shape = RoundedCornerShape(2.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) {
                                        Text("CHALLENGE: VIPER", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            mapViewModel.sendDirectMessage(activeTargetId, "EXECUTE: PROTOCOL PHANTOM")
                                            selectedRemoteNodeId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A148C)),
                                        shape = RoundedCornerShape(2.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) {
                                        Text("CODE: PHANTOM", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }

                                    Button(
                                        onClick = {
                                            mapViewModel.sendDirectMessage(activeTargetId, "FALLBACK TO RECON ZONE")
                                            selectedRemoteNodeId = null
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF006064)),
                                        shape = RoundedCornerShape(2.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) {
                                        Text("CODE: FALLBACK", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }
                        }

                        TextButton(
                            onClick = { selectedRemoteNodeId = null },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("ABORT", color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // ── Remote Kill Comm. Confirmation Dialog ──
        val killTargetKey = selectedRemoteNodeId
        if (showKillConfirmDialog && killTargetKey != null && permissions.canRemoteWipe) {
            val targetNode = remember(killTargetKey, nodes) {
                nodes.firstOrNull { node ->
                    node.num.toString() == killTargetKey ||
                            node.user?.id?.equals(killTargetKey, ignoreCase = true) == true
                }
            }
            val targetHexId = targetNode?.user?.id?.trim().orEmpty()
            val hasValidHexId = targetHexId.isNotBlank() && targetHexId.startsWith("!")

            AlertDialog(
                onDismissRequest = { showKillConfirmDialog = false },
                title = {
                    Text(
                        "⚠ REMOTE DESTROY COMMAND",
                        color = Color(0xFFE53935),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        "Are you absolutely certain you want to kill communications for $selectedRemoteNodeName?\n\n" +
                                "Target Node ID: ${if (hasValidHexId) targetHexId else "Unavailable (wait for node info)"}\n\n" +
                                "This will transmit an over-the-air payload instruction. The target device will immediately clear local mission data tables, flush secure parameters, and completely lock execution authorization.",
                        color = Color.White
                    )
                },
                containerColor = Color(0xFF121A16),
                confirmButton = {
                    Button(
                        onClick = {
                            if (!AccessControlState.permissions.canRemoteWipe) {
                                showKillConfirmDialog = false
                                selectedRemoteNodeId = null
                                return@Button
                            }
                            showKillConfirmDialog = false
                            if (hasValidHexId) {
                                battlefieldVm.sendRemoteWipe(targetHexId)
                            } else {
                                android.widget.Toast.makeText(
                                    context,
                                    "Node ID (!...) not available yet. Wait for node info and retry.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                            selectedRemoteNodeId = null
                        },
                        enabled = hasValidHexId,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))
                    ) {
                        Text("EXECUTE WIPE", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showKillConfirmDialog = false
                        selectedRemoteNodeId = null
                    }) {
                        Text("CANCEL", color = Color.Gray)
                    }
                }
            )
        }

        // ── Real-Time High-Precision Drone Plotting Engine ──
        var activeDroneMarker by remember { mutableStateOf<org.maplibre.android.annotations.Marker?>(null) }

        LaunchedEffect(liveDroneTarget, styleLoaded, mapLibreMap) {
            if (!styleLoaded) return@LaunchedEffect
            val map = mapLibreMap ?: return@LaunchedEffect

            val target = liveDroneTarget
            if (target == null) {
                activeDroneMarker?.let { marker ->
                    map.removeMarker(marker)
                    activeDroneMarker = null
                    android.util.Log.d("MapDroneTrack", "🧹 Map layer cleared: Drone marker removed due to inactivity timeout.")
                }
                return@LaunchedEffect
            }

            val targetPosition = LatLng(target.latitude, target.longitude)
            val currentMarker = activeDroneMarker
            if (currentMarker != null) {
                currentMarker.position = targetPosition
                currentMarker.title = target.deviceType
                currentMarker.snippet = "Alt: ${target.altitude}m | RF: ${target.frequency}MHz"
            } else {
                val iconFactory = org.maplibre.android.annotations.IconFactory.getInstance(context)

                val droneDrawable = if (org.meshtastic.app.R.drawable.marker_drone != 0) {
                    org.meshtastic.app.R.drawable.marker_drone
                } else {
                    android.R.drawable.ic_menu_compass
                }

                val drawable = androidx.core.content.res.ResourcesCompat.getDrawable(context.resources, droneDrawable, null)
                val targetSizeDp = 64
                val targetSizePx = (targetSizeDp * context.resources.displayMetrics.density).toInt()

                val bitmap = android.graphics.Bitmap.createBitmap(targetSizePx, targetSizePx, android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bitmap)

                val borderWidthPx = (2 * context.resources.displayMetrics.density).toInt()
                drawable?.setBounds(
                    borderWidthPx,
                    borderWidthPx,
                    canvas.width - borderWidthPx,
                    canvas.height - borderWidthPx
                )
                drawable?.draw(canvas)

                val borderPaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.RED
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = borderWidthPx.toFloat()
                    isAntiAlias = true
                }

                val centerX = canvas.width / 2f
                val centerY = canvas.height / 2f
                val radius = (canvas.width / 2f) - (borderWidthPx / 2f)
                canvas.drawCircle(centerX, centerY, radius, borderPaint)

                val customIcon = iconFactory.fromBitmap(bitmap)

                val markerOptions = org.maplibre.android.annotations.MarkerOptions()
                    .position(targetPosition)
                    .title(target.deviceType)
                    .snippet("Alt: ${target.altitude}m | RF: ${target.frequency}MHz")
                    .icon(customIcon)

                activeDroneMarker = map.addMarker(markerOptions)
                android.util.Log.d("MapDroneTrack", "🎯 Drone marker plotted on target layout: ${target.latitude}, ${target.longitude}")
            }
        }

        // LaunchedEffect to update the 1 km threat circle on the map
        LaunchedEffect(liveRfThreat, styleLoaded, mapLibreMap) {
            if (!styleLoaded) return@LaunchedEffect
            val map = mapLibreMap ?: return@LaunchedEffect
            MapLibreHelper.updateRfThreatZone(map, liveRfThreat)
        }
    }
}

@SuppressLint("MissingPermission")
private fun enableLocationComponent(map: MapLibreMap, context: Context) {
    val style = map.style ?: return
    try {
        val locationComponent = map.locationComponent
        val options = LocationComponentActivationOptions
            .builder(context, style)
            .useDefaultLocationEngine(true)
            .build()
        locationComponent.activateLocationComponent(options)
        locationComponent.isLocationComponentEnabled = false
        locationComponent.cameraMode = CameraMode.NONE
        locationComponent.renderMode = RenderMode.NORMAL
    } catch (e: Exception) {
        android.util.Log.e("MapLibre", "Location component error: ${e.message}")
    }
}

@SuppressLint("MissingPermission")
private fun getPhoneLocation(context: Context): android.location.Location? {
    return try {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        val providers = locationManager.getProviders(true)
        var bestLocation: android.location.Location? = null

        for (provider in providers) {
            val loc = locationManager.getLastKnownLocation(provider) ?: continue
            if (bestLocation == null || loc.accuracy < bestLocation.accuracy) {
                bestLocation = loc
            }
        }
        bestLocation
    } catch (_: Exception) {
        null
    }
}

@SuppressLint("MissingPermission")
private suspend fun requestFreshLocation(context: Context): android.location.Location? {
    return try {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        val providers = listOf(
            android.location.LocationManager.GPS_PROVIDER,
            android.location.LocationManager.NETWORK_PROVIDER,
            android.location.LocationManager.FUSED_PROVIDER
        ).filter {
            try {
                locationManager.isProviderEnabled(it)
            } catch (_: Exception) {
                false
            }
        }

        if (providers.isEmpty()) return getPhoneLocation(context)

        kotlinx.coroutines.withTimeoutOrNull(10000) {
            kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                val listener = object : android.location.LocationListener {
                    override fun onLocationChanged(location: android.location.Location) {
                        if (cont.isActive) cont.resumeWith(Result.success(location))
                        try {
                            locationManager.removeUpdates(this)
                        } catch (_: Exception) {}
                    }
                    override fun onProviderDisabled(provider: String) {}
                    override fun onProviderEnabled(provider: String) {}
                }

                var registered = false
                for (provider in providers) {
                    try {
                        locationManager.requestLocationUpdates(
                            provider, 0L, 0f, listener,
                            android.os.Looper.getMainLooper()
                        )
                        registered = true
                        break
                    } catch (_: Exception) {}
                }

                if (!registered) {
                    cont.resumeWith(Result.success(null))
                    return@suspendCancellableCoroutine
                }

                cont.invokeOnCancellation {
                    try {
                        locationManager.removeUpdates(listener)
                    } catch (_: Exception) {}
                }
            }
        } ?: getPhoneLocation(context)
    } catch (e: Exception) {
        android.util.Log.e("MarkerFix", "requestFreshLocation error: ${e.message}")
        getPhoneLocation(context)
    }
}