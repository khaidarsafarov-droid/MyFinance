package com.truckerload.presentation.uitest

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.premium.PaywallBenefit
import com.truckerload.presentation.premium.PaywallScreen
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Paywall on a short phone. The subscribe action is pinned: it is visible without
 * scrolling and stays fully above the navigation bar and the IME. Qualifiers are
 * 320×568dp at font scale 1.3.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h568dp", fontScale = 1.3f)
class PaywallScreenUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun smallScreen_subscribeCtaIsPinnedAboveNavigationBar() {
        val navBar = 48.dp
        composePaywall(navigationBar = navBar, ime = 0.dp)

        val screenHeightPx = screenHeightPx()
        val navBarPx = with(composeRule.density) { navBar.toPx() }
        val cta = pinnedSubscribeCta()
        assertFullyInside(
            node = cta,
            visibleBottom = screenHeightPx - navBarPx,
            label = "navigation bar",
        )
    }

    @Test
    fun smallScreen_featureRowsRender() {
        composePaywall(navigationBar = 48.dp, ime = 0.dp)
        val app = ApplicationProvider.getApplicationContext<Application>()
        val body = app.getString(R.string.premium_body)
        assertTrue(body.contains("Google Play"))
        assertFalse(body.contains("scanner, camera"))
        // No hardcoded catalog price: the number only ever comes from Play.
        assertFalse(body.contains("$"))

        // Play is not reachable under Robolectric, so the pill shows the neutral no-price copy.
        composeRule.waitForIdle()
        composeRule.onNodeWithText(app.getString(R.string.premium_price_pill_no_price)).assertIsDisplayed()
        // Contextual headline, the entry feature first, then the four grouped benefits.
        composeRule.onNodeWithText(app.getString(R.string.paywall_headline_telegram)).assertIsDisplayed()
        scrollIntoView(app.getString(R.string.premium_feature_telegram_title))
        scrollIntoView(app.getString(R.string.premium_included_title))
        PaywallBenefit.entries.forEach { benefit ->
            scrollIntoView(app.getString(benefit.title))
            scrollIntoView(app.getString(benefit.body))
        }
        // Every Premium feature belongs to exactly one benefit group.
        assertEquals(
            PremiumFeature.entries.toSet(),
            PaywallBenefit.entries.flatMap { it.covers }.toSet(),
        )
        assertEquals(PremiumFeature.entries.size, PaywallBenefit.entries.sumOf { it.covers.size })
        scrollIntoView(app.getString(R.string.premium_free_title))
        listOf(
            R.string.premium_free_loads,
            R.string.premium_free_diesel,
            R.string.premium_free_pay,
            R.string.premium_free_deadhead,
            R.string.premium_free_photos,
            R.string.premium_free_goal,
            R.string.premium_free_week_text,
            R.string.premium_free_backup,
        ).forEach { scrollIntoView(app.getString(it)) }
    }

    @Test
    fun smallScreen_subscribeCtaIsPinnedAboveIme() {
        val navBar = 48.dp
        val ime = 240.dp
        composePaywall(navigationBar = navBar, ime = ime)

        val screenHeightPx = screenHeightPx()
        val coveredPx = with(composeRule.density) { maxOf(navBar, ime).toPx() }
        val cta = pinnedSubscribeCta()
        assertFullyInside(
            node = cta,
            visibleBottom = screenHeightPx - coveredPx,
            label = "IME",
        )
    }

    private fun composePaywall(navigationBar: Dp, ime: Dp) {
        val config = composeRule.activity.resources.configuration
        assertEquals(320, config.screenWidthDp)
        assertEquals(568, config.screenHeightDp)
        assertEquals(1.3f, config.fontScale, 0.01f)

        val density = composeRule.density.density
        val statusPx = (24f * density).toInt()
        val navPx = (navigationBar.value * density).toInt()
        val imePx = (ime.value * density).toInt()
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusPx, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navPx))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imePx))
            .build()

        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
                TruckerLoadTheme(darkTheme = true, dynamicColor = false) {
                    PaywallScreen(feature = PremiumFeature.TELEGRAM, onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun scrollIntoView(text: String) {
        composeRule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
    }

    private fun pinnedSubscribeCta(): SemanticsNode {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val loading = app.getString(R.string.premium_price_loading)
        val trial = app.getString(R.string.premium_subscribe)
        val ctaMatcher = hasClickAction() and (
            hasText(loading, substring = true) or
                hasText(trial, substring = true) or
                hasText("Subscribe", substring = true)
            )

        composeRule.onNodeWithText(app.getString(R.string.premium_title)).assertIsDisplayed()
        val offset = composeRule.onNode(hasScrollAction()).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()
        assertEquals("list must not be scrolled", 0f, offset, 0.5f)
        // Visible without any scroll: the footer is outside the scrolling list.
        return composeRule.onNode(ctaMatcher).assertIsDisplayed().fetchSemanticsNode()
    }

    private fun screenHeightPx(): Float {
        val heightDp = composeRule.activity.resources.configuration.screenHeightDp
        return with(composeRule.density) { heightDp.dp.toPx() }
    }

    private fun assertFullyInside(node: SemanticsNode, visibleBottom: Float, label: String) {
        val root = node.semanticsRoot()
        val bounds = node.boundsInRoot
        val width = root.boundsInRoot.width
        assertTrue(
            "CTA bounds $bounds should sit fully above the $label " +
                "(visibleBottom=$visibleBottom, rootWidth=$width, root=${root.boundsInRoot})",
            bounds.width > 0f &&
                bounds.height > 0f &&
                bounds.top >= -1f &&
                bounds.left >= -1f &&
                bounds.right <= width + 1f &&
                bounds.bottom <= visibleBottom + 1f,
        )
    }

    private fun SemanticsNode.semanticsRoot(): SemanticsNode {
        var current = this
        while (current.parent != null) {
            current = current.parent!!
        }
        return current
    }
}
