package com.truckerload.presentation.uitest

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.screens.add.EquipmentTypeChipRow
import com.truckerload.presentation.screens.add.bleedHorizontally
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression: the equipment chips sit inside the "Ещё" block of the manual add-load form.
 * The row used `Modifier.padding(horizontal = (-12).dp)`, which throws
 * "Padding must be non-negative" the moment the block is expanded.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class EquipmentTypeChipRowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun equipmentChipsComposeInsideMoreDetailsCard() {
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp).padding(12.dp)) {
                    EquipmentTypeChipRow(selected = null, onSelect = {}, title = null)
                }
            }
        }
        composeRule.onAllNodes(hasClickAction()).onFirst().assertIsDisplayed()
    }

    @Test
    fun bleedHorizontallyWidensChildByTheInsetOnBothSides() {
        composeRule.setContent {
            Box(modifier = Modifier.width(360.dp).padding(12.dp)) {
                Box(modifier = Modifier.fillMaxWidth().bleedHorizontally(12.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().height(10.dp).testTag("inner"))
                }
            }
        }
        val bounds = composeRule.onNodeWithTag("inner").getUnclippedBoundsInRoot()
        assertEquals(0f, bounds.left.value, 0.5f)
        assertEquals(360f, (bounds.right - bounds.left).value, 0.5f)
    }
}
