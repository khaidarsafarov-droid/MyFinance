package com.truckerload.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.usecase.ForecastTrend
import com.truckerload.domain.usecase.WeekForecast
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.motionDurationMs
import java.util.Locale

@Composable
fun ForecastCard(forecast: WeekForecast, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    val trendColor = when (forecast.trend) {
        ForecastTrend.ABOVE -> tc.AccentProfit
        ForecastTrend.ON_TRACK -> tc.AccentWarning
        ForecastTrend.BELOW -> tc.AccentExpense
    }
    val reduceMotion = LocalReduceMotion.current
    val animatedProgressState = animateFloatAsState(
        targetValue = forecast.progressPercent.coerceIn(0f, 1f),
        animationSpec = tween(motionDurationMs(reduceMotion, 500)),
        label = "forecastProgress",
    )

    val message = when (forecast.trend) {
        ForecastTrend.ABOVE -> stringResource(R.string.forecast_above, forecast.deltaAmount)
        ForecastTrend.ON_TRACK -> stringResource(R.string.forecast_on_track)
        ForecastTrend.BELOW -> stringResource(R.string.forecast_below, -forecast.deltaAmount)
    }

    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tc.CardBackground),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.forecast_expected, forecast.basedOnWeeks),
                style = MaterialTheme.typography.labelMedium,
                color = tc.TextSecondary,
            )
            Text(
                text = "$${String.format(Locale.US, "%,.0f", forecast.expectedRate)}",
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.forecast_actual, forecast.currentRate),
                style = MaterialTheme.typography.titleMedium,
                color = tc.TextPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { animatedProgressState.value },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .padding(vertical = 2.dp),
                color = trendColor,
                trackColor = tc.TextSecondary.copy(alpha = 0.35f),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = trendColor,
            )
            Text(
                text = stringResource(R.string.forecast_based_on_weeks, forecast.basedOnWeeks),
                style = MaterialTheme.typography.labelSmall,
                color = tc.TextLabel,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
