package com.truckerload.presentation.premium

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class PremiumPlanPickerTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val monthly = PremiumPlanQuote(
        PremiumPlan.MONTHLY,
        "$4.99",
        PremiumPolicy.US_MONTHLY_PRICE_MICROS,
        "P14D",
        "USD",
    )
    private val yearly = PremiumPlanQuote(
        PremiumPlan.YEARLY,
        "$49.99",
        PremiumPolicy.US_YEARLY_PRICE_MICROS,
        "P14D",
        "USD",
    )

    @Test
    fun yearlyFromPlay_showsBothPlansWithPlaySavings() {
        var picked = PremiumPlan.MONTHLY
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false) {
                var plan by remember { mutableStateOf(PremiumPlan.MONTHLY) }
                PremiumPlanPicker(
                    quote = PremiumOfferQuote("$4.99", includesFreeMonth = false, plans = listOf(monthly, yearly)),
                    selected = plan,
                    onSelect = {
                        plan = it
                        picked = it
                    },
                )
            }
        }
        composeRule.onNodeWithText("$4.99/month").assertExists()
        composeRule.onNodeWithText("$49.99/year").assertExists()
        composeRule.onNodeWithText("$4.17/mo").assertExists()
        composeRule.onNodeWithText("Save 16% · $9.89").assertExists()
        composeRule.onAllNodesWithText("14 days free").assertCountEquals(2)
        composeRule.onNodeWithText("Yearly").performClick()
        assertEquals(PremiumPlan.YEARLY, picked)
    }

    @Test
    fun noYearlyBasePlan_drawsNothing() {
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = false, dynamicColor = false) {
                PremiumPlanPicker(
                    quote = PremiumOfferQuote("$4.99", includesFreeMonth = false, plans = listOf(monthly)),
                    selected = PremiumPlan.MONTHLY,
                    onSelect = {},
                )
            }
        }
        composeRule.onNodeWithText("Yearly").assertDoesNotExist()
        composeRule.onNodeWithText("Choose a plan").assertDoesNotExist()
    }
}
