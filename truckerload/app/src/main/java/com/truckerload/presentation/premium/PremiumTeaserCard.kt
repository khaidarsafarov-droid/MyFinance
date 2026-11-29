package com.truckerload.presentation.premium

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.components.DashboardCard
import com.truckerload.presentation.components.DashboardPremiumTag
import com.truckerload.presentation.theme.LocalBrandPalette

/**
 * Soft Premium teaser on a free screen: gold tag, one line of value, one action.
 * It never blocks the free flow around it; tapping it opens the paywall on top.
 */
@Composable
fun PremiumTeaserCard(title: String, body: String, action: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    DashboardCard(modifier = modifier.clickable(role = Role.Button, onClick = onOpen)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DashboardPremiumTag(locked = true)
            val type = MaterialTheme.typography
            Text(text = title, color = brand.textPrimary, style = type.titleMedium, fontWeight = FontWeight.Bold)
            Text(text = body, color = brand.textSecondary, style = type.bodyMedium)
            Text(text = action, color = brand.goldTagText, style = type.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}
