@file:Suppress("ktlint")

package com.truckerload.presentation.components
import android.content.Context
import android.util.Log
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.data.geojson.GeoJsonFeature
import com.google.maps.android.data.geojson.GeoJsonLayer
import com.google.maps.android.data.geojson.GeoJsonPolygonStyle
import com.truckerload.R
import com.truckerload.presentation.components.StateRating
import com.truckerload.presentation.components.getStateDisplayName
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.LocalSemantics
import com.truckerload.presentation.theme.motionDurationMs
import com.truckerload.utils.logFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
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
private val COLOR_NO_DATA = 0xFF64748B.toInt()
private val COLOR_BORDER = 0xFF000000.toInt()
private val COLOR_SELECTED_SHADOW = 0xFF78838F.toInt()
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
@OptIn(ExperimentalLayoutApi::class)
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
    val topStateCodes = remember(metrics) {
        metrics.sortedByDescending { it.revenue }.take(6).map { it.code }
    }
    val selected = if (selectedCode.isNotBlank()) byCode[selectedCode] else null
    val reduceMotion = LocalReduceMotion.current
    val darkMap = MaterialTheme.colorScheme.background.luminance() < DARK_MAP_LUMINANCE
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
                val lifecycleOwner = LocalLifecycleOwner.current

                LaunchedEffect(geoJson, mapView) {
                    val json = geoJson ?: return@LaunchedEffect
                    val view = mapView ?: return@LaunchedEffect
                    if (geoJsonLayer != null) return@LaunchedEffect
                    view.getMapAsync { googleMap ->
                        if (geoJsonLayer != null) return@getMapAsync
                        googleMap.attachGeoJsonLayer(
                            json = json,
                            byCode = byCode,
                            selectedCode = selectedCode,
                            onStateSelected = onStateSelected,
                            onReady = { geoJsonLayer = it },
                        )
                    }
                }

                LaunchedEffect(metrics, selectedCode, geoJsonLayer) {
                    val layer = geoJsonLayer ?: return@LaunchedEffect
                    if (styledMetrics === metrics && styledSelected != null) {
                        if (styledSelected != selectedCode) {
                            applyStateStyles(
                                layer = layer,
                                byCode = byCode,
                                selectedCode = selectedCode,
                                onlyCodes = setOfNotNull(
                                    styledSelected?.takeIf { it.isNotBlank() },
                                    selectedCode.takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    } else {
                        applyStateStyles(layer, byCode, selectedCode)
                    }
                    styledMetrics = metrics
                    styledSelected = selectedCode
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> mapView?.onStart()
                            Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                            Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
                            Lifecycle.Event.ON_STOP -> mapView?.onStop()
                            Lifecycle.Event.ON_DESTROY -> mapView?.onDestroy()
                            else -> {}
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        // FIX: leaving the Map screen while Activity lives never fired ON_DESTROY
                        geoJsonLayer?.removeLayerFromMap()
                        geoJsonLayer = null
                        mapView?.onPause()
                        mapView?.onStop()
                        mapView?.onDestroy()
                        mapView = null
                    }
                }

                LaunchedEffect(darkMap, googleMapRef) {
                    googleMapRef?.setMapStyle(mapStyleOptions(darkMap))
                }

                AndroidView(
                    factory = { ctx ->
                        MapView(ctx).apply {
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
                            // MapView needs onStart/onResume to load tiles; call immediately if already started
                            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                                onStart()
                                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                    onResume()
                                }
                            }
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
                                googleMapRef = googleMap
                                googleMap.setMapStyle(mapStyleOptions(darkMap))
                                geoJson?.let { json ->
                                    googleMap.attachGeoJsonLayer(
                                        json = json,
                                        byCode = byCode,
                                        selectedCode = selectedCode,
                                        onStateSelected = onStateSelected,
                                        onReady = { geoJsonLayer = it },
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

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

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .background(LocalSemantics.current.successContainer, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            stringResource(R.string.map_rating_good),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalSemantics.current.success,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .background(LocalSemantics.current.dangerContainer, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            stringResource(R.string.map_rating_low),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalSemantics.current.danger,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .background(LocalSemantics.current.warningContainer, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            stringResource(R.string.map_rating_neutral),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .background(Color(COLOR_NO_DATA), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            stringResource(R.string.map_rating_no_data),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppFilterChip(
                    selected = selectedCode.isBlank(),
                    onClick = { onStateSelected("") },
                    label = { Text(stringResource(R.string.stats_reset_filters)) },
                )
                topStateCodes.forEach { code ->
                    AppFilterChip(
                        selected = code == selectedCode,
                        onClick = { onStateSelected(code) },
                        label = { Text(code) },
                    )
                }
            }
            val enterMs = motionDurationMs(reduceMotion, 220)
            val exitMs = motionDurationMs(reduceMotion, 180)
            AnimatedVisibility(
                visible = selected != null,
                enter = fadeIn(tween(enterMs)) + slideInVertically(tween(enterMs)) { it / 4 },
                exit = fadeOut(tween(exitMs)) + slideOutVertically(tween(exitMs)) { it / 4 },
            ) {
                selected?.let { state ->
                    val rpmNumber = if (com.truckerload.domain.units.DisplayUnits.isMetric) {
                        com.truckerload.domain.units.MeasurementUnits.displayRatePerDistance(state.revenuePerMile)
                    } else {
                        state.revenuePerMile
                    }
                    val rpmStr = if (state.trips > 0) {
                        String.format(Locale.getDefault(), "%.2f", rpmNumber)
                    } else {
                        "—"
                    }
                    val grossStr = String.format(Locale.getDefault(), "%,.0f", state.revenue)
                    val ratingLabel = when (state.rating) {
                        StateRating.GOOD -> stringResource(R.string.map_rating_good)
                        StateRating.BAD -> stringResource(R.string.map_rating_bad)
                        StateRating.NEUTRAL -> stringResource(R.string.map_rating_neutral)
                        StateRating.NO_DATA -> stringResource(R.string.map_rating_no_data)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.map_state_trips,
                                    getStateDisplayName(state.code),
                                    state.code,
                                    pluralStringResource(R.plurals.map_trip_count, state.trips, state.trips),
                                ),
                                style = AppTypography.CardTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(
                                    if (com.truckerload.domain.units.DisplayUnits.isMetric) {
                                        R.string.map_rpm_per_km
                                    } else {
                                        R.string.map_rpm_per_mile
                                    },
                                    rpmStr,
                                ),
                                modifier = Modifier.padding(top = 4.dp),
                                style = AppTypography.Body,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.map_gross_label, grossStr),
                                modifier = Modifier.padding(top = 2.dp),
                                style = AppTypography.Body,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.map_rating_format, ratingLabel),
                                modifier = Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val cachedGeoJson = AtomicReference<JSONObject?>()
private val geoJsonCacheReady = AtomicBoolean(false)

private fun peekCachedGeoJson(): JSONObject? = if (geoJsonCacheReady.get()) cachedGeoJson.get() else null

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
        cachedGeoJson.set(parsed)
        geoJsonCacheReady.set(true)
        parsed
    }
}

private fun GoogleMap.attachGeoJsonLayer(
    json: JSONObject,
    byCode: Map<String, USStateMetric>,
    selectedCode: String,
    onStateSelected: (String) -> Unit,
    onReady: (GeoJsonLayer) -> Unit,
) {
    try {
        val layer = GeoJsonLayer(this, json)
        layer.addLayerToMap()
        applyStateStyles(layer, byCode, selectedCode)
        layer.setOnFeatureClickListener { feature ->
            val name = feature.getProperty("name") ?: return@setOnFeatureClickListener
            val code = STATE_NAME_TO_ABBR[name] ?: name
            onStateSelected(code)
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
    onlyCodes: Set<String>? = null,
) {
    for (feature in layer.features) {
        applyFeatureStyle(feature, byCode, selectedCode, onlyCodes)
    }
}

private fun applyFeatureStyle(feature: GeoJsonFeature, byCode: Map<String, USStateMetric>, selectedCode: String, onlyCodes: Set<String>?) {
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
        StateRating.NO_DATA -> COLOR_NO_DATA
    }
    feature.polygonStyle = GeoJsonPolygonStyle().apply {
        this.fillColor = fillColor
        setStrokeColor(if (isSelected) COLOR_SELECTED_SHADOW else COLOR_BORDER)
        setStrokeWidth(if (isSelected) STROKE_WIDTH_SELECTED else STROKE_WIDTH_NORMAL)
        if (isSelected) setZIndex(10f)
    }
}
