@file:Suppress("ktlint")

package com.truckerload.presentation.components
import android.content.Context
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.content.ComponentCallbacks2
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.data.geojson.GeoJsonFeature
import com.google.maps.android.data.geojson.GeoJsonLayer
import com.google.maps.android.data.geojson.GeoJsonPolygonStyle
import com.truckerload.R
import com.truckerload.presentation.components.StateRating
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.utils.logFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.lang.ref.SoftReference
import java.util.concurrent.atomic.AtomicReference

private val STATE_NAME_TO_ABBR = mapOf(
    "Alabama" to "AL", "Alaska" to "AK", "Arizona" to "AZ", "Arkansas" to "AR",
    "California" to "CA", "Colorado" to "CO", "Connecticut" to "CT", "Delaware" to "DE",
    "District of Columbia" to "DC", "Florida" to "FL", "Georgia" to "GA", "Hawaii" to "HI",
    "Idaho" to "ID", "Illinois" to "IL", "Indiana" to "IN", "Iowa" to "IA", "Kansas" to "KS",
    "Kentucky" to "KY", "Louisiana" to "LA", "Maine" to "ME", "Maryland" to "MD",
    "Massachusetts" to "MA", "Michigan" to "MI", "Minnesota" to "MN", "Mississippi" to "MS",
    "Missouri" to "MO", "Montana" to "MT", "Nebraska" to "NE", "Nevada" to "NV",
    "New Hampshire" to "NH", "New Jersey" to "NJ", "New Mexico" to "NM", "New York" to "NY",
    "North Carolina" to "NC", "North Dakota" to "ND", "Ohio" to "OH", "Oklahoma" to "OK",
    "Oregon" to "OR", "Pennsylvania" to "PA", "Rhode Island" to "RI", "South Carolina" to "SC",
    "South Dakota" to "SD", "Tennessee" to "TN", "Texas" to "TX", "Utah" to "UT",
    "Vermont" to "VT", "Virginia" to "VA", "Washington" to "WA", "West Virginia" to "WV",
    "Wisconsin" to "WI", "Wyoming" to "WY", "Puerto Rico" to "PR",
)

private val COLOR_GOOD = 0xFF4ADE80.toInt()
private val COLOR_BAD = 0xFFF87171.toInt()
private val COLOR_NEUTRAL = 0xFFFDE047.toInt()
private val COLOR_LOW_DATA = 0xFF94A3B8.toInt()
private val COLOR_NO_DATA = 0xFF475569.toInt()
private val COLOR_BORDER = 0xFF000000.toInt()
private val STROKE_WIDTH_NORMAL = 2f
private val STROKE_WIDTH_SELECTED = 5f

private val MAP_STYLE = """[
  {"featureType":"poi","elementType":"labels","stylers":[{"visibility":"off"}]},
  {"featureType":"transit","stylers":[{"visibility":"off"}]},
  {"featureType":"water","elementType":"geometry.fill","stylers":[{"color":"#d3d3d3"}]},
  {"featureType":"landscape","elementType":"geometry.fill","stylers":[{"color":"#f5f5f5"}]}
]"""

private const val MAP_STYLE_DARK = """[
  {"elementType":"geometry","stylers":[{"color":"#1f2a37"}]},
  {"elementType":"labels.text.fill","stylers":[{"color":"#d6d3d1"}]},
  {"elementType":"labels.text.stroke","stylers":[{"color":"#1f2a37"}]},
  {"featureType":"poi","elementType":"labels","stylers":[{"visibility":"off"}]},
  {"featureType":"transit","stylers":[{"visibility":"off"}]},
  {"featureType":"road","elementType":"geometry","stylers":[{"color":"#38414e"}]},
  {"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#64748b"}]},
  {"featureType":"water","elementType":"geometry.fill","stylers":[{"color":"#0f172a"}]},
  {"featureType":"landscape","elementType":"geometry.fill","stylers":[{"color":"#1f2a37"}]}
]"""

private const val DARK_MAP_LUMINANCE = 0.5f

private fun mapStyleOptions(dark: Boolean): MapStyleOptions = MapStyleOptions(if (dark) MAP_STYLE_DARK else MAP_STYLE)

@Suppress("LongMethod")
@Composable
fun GoogleMapsHeatmapCard(
    metrics: List<USStateMetric>,
    selectedCode: String,
    refreshing: Boolean,
    onStateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Wider continental framing for fullscreen; default keeps the compact card view. */
    initialZoom: Float = 4f,
    onExpandClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val geoJson by produceState(
        initialValue = peekCachedGeoJson(),
        key1 = appContext,
    ) {
        value = withContext(Dispatchers.Default) { loadGeoJsonFromRaw(appContext) }
    }
    val byCode = remember(metrics) { metrics.associateBy { it.code } }
    // Every state with trips, in the caller's order (most trips first); the chip rail scrolls.
    val chipStateCodes = remember(metrics) { metrics.filter { it.trips > 0 }.map { it.code } }
    val onStateSelectedState = rememberUpdatedState(onStateSelected)
    val selectedStroke = LocalBrandPalette.current.goldEnd.toArgb()
    val darkMap = MaterialTheme.colorScheme.background.luminance() < DARK_MAP_LUMINANCE
    val mapBackground = MaterialTheme.colorScheme.background.toArgb()
    var googleMapRef by remember { mutableStateOf<GoogleMap?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true),
            ) {
                var mapView by remember { mutableStateOf<MapView?>(null) }
                var geoJsonLayer by remember { mutableStateOf<GeoJsonLayer?>(null) }
                var styledMetrics by remember { mutableStateOf<List<USStateMetric>?>(null) }
                var styledSelected by remember { mutableStateOf<String?>(null) }
                var styledStroke by remember { mutableStateOf<Int?>(null) }
                val lifecycleOwner = LocalLifecycleOwner.current

                LaunchedEffect(geoJson, mapView) {
                    val json = geoJson ?: return@LaunchedEffect
                    val view = mapView ?: return@LaunchedEffect
                    if (geoJsonLayer != null) return@LaunchedEffect
                    view.getMapAsync { googleMap ->
                        if (geoJsonLayer != null) return@getMapAsync
                        googleMap.attachGeoJsonLayer(
                            json = json,
                            onStateSelected = onStateSelectedState,
                            onReady = { geoJsonLayer = it },
                        )
                    }
                }

                LaunchedEffect(metrics, selectedCode, geoJsonLayer, selectedStroke) {
                    val layer = geoJsonLayer ?: return@LaunchedEffect
                    val selectionOnly = styledMetrics === metrics &&
                        styledSelected != null &&
                        styledStroke == selectedStroke
                    if (selectionOnly && styledSelected != selectedCode) {
                        applyStateStyles(
                            layer = layer,
                            byCode = byCode,
                            selectedCode = selectedCode,
                            selectedStroke = selectedStroke,
                            onlyCodes = setOfNotNull(
                                styledSelected?.takeIf { it.isNotBlank() },
                                selectedCode.takeIf { it.isNotBlank() },
                            ),
                        )
                    } else if (!selectionOnly) {
                        applyStateStyles(layer, byCode, selectedCode, selectedStroke)
                    }
                    styledMetrics = metrics
                    styledSelected = selectedCode
                    styledStroke = selectedStroke
                }

                LaunchedEffect(darkMap, googleMapRef) {
                    googleMapRef?.setMapStyle(mapStyleOptions(darkMap))
                }

                AndroidView(
                    factory = { ctx ->
                        val options = GoogleMapOptions().backgroundColor(mapBackground)
                        MapView(ctx, options).apply {
                            setBackgroundColor(mapBackground)
                            onCreate(null)
                            mapView = this
                            // Prefer map gestures over parent vertical scroll.
                            setOnTouchListener { v, event ->
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN,
                                    MotionEvent.ACTION_MOVE,
                                    -> v.parent?.requestDisallowInterceptTouchEvent(true)

                                    MotionEvent.ACTION_UP,
                                    MotionEvent.ACTION_CANCEL,
                                    -> v.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                                false
                            }
                            // onStart/onResume come from the lifecycle observer, including its catch-up.
                            getMapAsync { googleMap ->
                                googleMap.uiSettings.apply {
                                    isZoomControlsEnabled = true
                                    isZoomGesturesEnabled = true
                                    isScrollGesturesEnabled = true
                                    isRotateGesturesEnabled = false
                                    isTiltGesturesEnabled = false
                                    isCompassEnabled = true
                                }
                                googleMap.moveCamera(
                                    CameraUpdateFactory.newLatLngZoom(LatLng(39.5, -98.35), initialZoom),
                                )
                                // Frame the lower 48 once the view has a size (bounds need a laid-out map).
                                googleMap.setOnMapLoadedCallback { googleMap.frameConus(context) }
                                googleMapRef = googleMap
                                googleMap.setMapStyle(mapStyleOptions(darkMap))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                val boundMap = mapView
                DisposableEffect(lifecycleOwner, boundMap) {
                    val mv = boundMap ?: return@DisposableEffect onDispose {}
                    // 0 idle, 1 started, 2 resumed. Avoid a second onDestroy from the activity.
                    val phase = intArrayOf(0)
                    fun sync(event: Lifecycle.Event) {
                        when (event) {
                            Lifecycle.Event.ON_START -> {
                                mv.onStart()
                                phase[0] = 1
                            }
                            Lifecycle.Event.ON_RESUME -> {
                                mv.onResume()
                                phase[0] = 2
                            }
                            Lifecycle.Event.ON_PAUSE -> {
                                if (phase[0] == 2) mv.onPause()
                                if (phase[0] > 0) phase[0] = 1
                            }
                            Lifecycle.Event.ON_STOP -> {
                                if (phase[0] >= 1) mv.onStop()
                                phase[0] = 0
                            }
                            else -> Unit
                        }
                    }
                    val observer = LifecycleEventObserver { _, event -> sync(event) }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    mapViewCatchUp(lifecycleOwner.lifecycle.currentState).forEach { sync(it) }
                    val lowMem = object : ComponentCallbacks2 {
                        override fun onConfigurationChanged(newConfig: android.content.res.Configuration) = Unit
                        override fun onLowMemory() {
                            mv.onLowMemory()
                        }
                        override fun onTrimMemory(level: Int) {
                            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                                mv.onLowMemory()
                                cachedGeoJson.set(null)
                            }
                        }
                    }
                    appContext.registerComponentCallbacks(lowMem)
                    onDispose {
                        appContext.unregisterComponentCallbacks(lowMem)
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        geoJsonLayer?.removeLayerFromMap()
                        geoJsonLayer = null
                        if (phase[0] == 2) mv.onPause()
                        if (phase[0] >= 1) mv.onStop()
                        mv.onDestroy()
                        if (mapView === mv) mapView = null
                    }
                }

                if (onExpandClick != null) {
                    IconButton(
                        onClick = onExpandClick,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .background(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                RoundedCornerShape(12.dp),
                            ),
                    ) {
                        Icon(
                            imageVector = AppIcons.Fullscreen,
                            contentDescription = stringResource(R.string.map_expand_fullscreen),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                LegendDot(COLOR_GOOD, R.string.rate_map_legend_above)
                LegendDot(COLOR_NEUTRAL, R.string.rate_map_legend_average)
                LegendDot(COLOR_BAD, R.string.rate_map_legend_below)
                LegendDot(COLOR_LOW_DATA, R.string.rate_map_legend_low_data)
                LegendDot(COLOR_NO_DATA, R.string.map_rating_no_data)
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppFilterChip(
                    selected = selectedCode.isBlank(),
                    onClick = { onStateSelected("") },
                    label = { Text(stringResource(R.string.map_all_states)) },
                )
                chipStateCodes.forEach { code ->
                    AppFilterChip(
                        selected = code == selectedCode,
                        onClick = { onStateSelected(code) },
                        label = { Text(code) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(fill: Int, labelRes: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(10.dp).background(Color(fill), CircleShape))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Continental US (lower 48): SW 24.4,-125.0 / NE 49.5,-66.5; shared with iOS. */
@Suppress("MagicNumber")
internal val CONUS_BOUNDS = LatLngBounds(LatLng(24.4, -125.0), LatLng(49.5, -66.5))
private const val CONUS_PADDING_DP = 16

private fun GoogleMap.frameConus(context: Context) {
    val padding = (CONUS_PADDING_DP * context.resources.displayMetrics.density).toInt()
    try {
        moveCamera(CameraUpdateFactory.newLatLngBounds(CONUS_BOUNDS, padding))
    } catch (e: IllegalStateException) {
        logFailure("GoogleMapsHeatmap", "CONUS framing skipped", e)
    }
}

private val cachedGeoJson = AtomicReference<SoftReference<JSONObject>?>()

private fun peekCachedGeoJson(): JSONObject? = cachedGeoJson.get()?.get()

/** Events MapView missed because the observer is attached after the activity is already resumed. */
internal fun mapViewCatchUp(state: Lifecycle.State): List<Lifecycle.Event> = when {
    state.isAtLeast(Lifecycle.State.RESUMED) -> listOf(Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME)
    state.isAtLeast(Lifecycle.State.STARTED) -> listOf(Lifecycle.Event.ON_START)
    else -> emptyList()
}

private fun loadGeoJsonFromRaw(context: Context): JSONObject? = peekCachedGeoJson() ?: synchronized(cachedGeoJson) {
    peekCachedGeoJson() ?: run {
        val parsed = try {
            val json = context.resources.openRawResource(R.raw.us_states).bufferedReader().readText()
            JSONObject(json)
        } catch (e: java.io.IOException) {
            logFailure("GoogleMapsHeatmap", "state outlines failed", e)
            null
        } catch (e: org.json.JSONException) {
            logFailure("GoogleMapsHeatmap", "state outlines failed", e)
            null
        }
        if (parsed != null) cachedGeoJson.set(SoftReference(parsed))
        parsed
    }
}

private fun GoogleMap.attachGeoJsonLayer(
    json: JSONObject,
    onStateSelected: State<(String) -> Unit>,
    onReady: (GeoJsonLayer) -> Unit,
) {
    try {
        val layer = GeoJsonLayer(this, json)
        layer.addLayerToMap()
        layer.setOnFeatureClickListener { feature ->
            val name = feature.getProperty("name") ?: return@setOnFeatureClickListener
            val code = STATE_NAME_TO_ABBR[name] ?: name
            onStateSelected.value(code)
        }
        onReady(layer)
    } catch (e: IllegalArgumentException) {
        logFailure("GoogleMapsHeatmap", "GeoJSON layer failed", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalStateException) {
        logFailure("GoogleMapsHeatmap", "GeoJSON layer failed", e)
    }
}

private fun applyStateStyles(
    layer: GeoJsonLayer,
    byCode: Map<String, USStateMetric>,
    selectedCode: String,
    selectedStroke: Int,
    onlyCodes: Set<String>? = null,
) {
    for (feature in layer.features) {
        applyFeatureStyle(feature, byCode, selectedCode, selectedStroke, onlyCodes)
    }
}

@Suppress("CyclomaticComplexMethod")
private fun applyFeatureStyle(
    feature: GeoJsonFeature,
    byCode: Map<String, USStateMetric>,
    selectedCode: String,
    selectedStroke: Int,
    onlyCodes: Set<String>?,
) {
    val name = feature.getProperty("name") ?: return
    val code = STATE_NAME_TO_ABBR[name] ?: name
    if (onlyCodes != null && code !in onlyCodes) return
    val metric = byCode[code]
    val rating = metric?.rating ?: StateRating.NO_DATA
    val isSelected = code == selectedCode
    val fillColor = when (rating) {
        StateRating.GOOD -> COLOR_GOOD
        StateRating.BAD -> COLOR_BAD
        StateRating.NEUTRAL -> COLOR_NEUTRAL
        StateRating.LOW_DATA -> COLOR_LOW_DATA
        StateRating.NO_DATA -> COLOR_NO_DATA
    }
    feature.polygonStyle = GeoJsonPolygonStyle().apply {
        this.fillColor = fillColor
        setStrokeColor(if (isSelected) selectedStroke else COLOR_BORDER)
        setStrokeWidth(if (isSelected) STROKE_WIDTH_SELECTED else STROKE_WIDTH_NORMAL)
        if (isSelected) setZIndex(10f)
    }
}
