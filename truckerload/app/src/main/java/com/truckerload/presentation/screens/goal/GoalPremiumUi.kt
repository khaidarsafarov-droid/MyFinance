package com.truckerload.presentation.screens.goal

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.DashboardPremiumTag
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.LocalBrandPalette

/**
 * Free vs Premium on the goal tab (Gemini: "hook free, decisions in Premium").
 * Free: the goal, earned, %, remaining. Premium: pace verdict, per-day need, after-diesel,
 * breakeven, load helper, day plan, history. The entitlement check is the store subscription.
 */
internal data class GoalPremiumUi(val unlocked: Boolean = true, val onOpen: () -> Unit = {})

/** The one entitlement check the goal tab uses: the shared Premium status for [PremiumFeature.WEEKLY_GOAL]. */
@Composable
internal fun rememberGoalPremium(onOpen: () -> Unit): GoalPremiumUi {
    val status by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    return GoalPremiumUi(unlocked = status.allows(PremiumFeature.WEEKLY_GOAL), onOpen = onOpen)
}

/**
 * Premium block for free users: the real content, blurred and dimmed, with one quiet line on top.
 * It is not a prompt: nothing pops up, and the paywall opens only when the driver taps it.
 */
@Composable
internal fun GoalPremiumTeaser(premium: GoalPremiumUi, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (premium.unlocked) {
        Box(modifier) { content() }
        return
    }
    val brand = LocalBrandPalette.current
    val label = stringResource(R.string.goal_premium_teaser_action)
    Box(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .heightIn(min = 220.dp)
            .clip(RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.blur(TEASER_BLUR.dp).clearAndSetSemantics { }) { content() }
        Box(
            modifier = Modifier
                .matchParentSize()
                // Blur needs Android 12; the scrim keeps older phones from showing the numbers.
                .background(brand.page.copy(alpha = teaserScrimAlpha()))
                .clickable(role = Role.Button, onClickLabel = label, onClick = premium.onOpen),
            contentAlignment = Alignment.Center,
        ) {
            // The label sits inside the clickable scrim. A sibling drawn on top would eat the tap.
            TeaserPanel(label)
        }
    }
}

@Composable
private fun TeaserPanel(label: String) {
    val brand = LocalBrandPalette.current
    Column(
        modifier = Modifier
            .padding(20.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(brand.card)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DashboardPremiumTag(locked = true)
        Text(
            text = stringResource(R.string.goal_premium_teaser_title),
            color = brand.textPrimary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.goal_premium_teaser_body),
            color = brand.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        val action = MaterialTheme.typography.labelLarge
        Text(text = label, color = brand.goldTagText, style = action, fontWeight = FontWeight.Bold)
    }
}

private fun teaserScrimAlpha(): Float = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
    TEASER_SCRIM_ALPHA_LEGACY
} else {
    TEASER_SCRIM_ALPHA
}

private const val TEASER_BLUR = 10
private const val TEASER_SCRIM_ALPHA = 0.8f
private const val TEASER_SCRIM_ALPHA_LEGACY = 0.94f
