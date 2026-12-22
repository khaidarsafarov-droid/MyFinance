package com.truckerload.presentation.uitest

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.presentation.screens.home.HomeScreenTopBar
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Home top bar brand title must stay fully visible: "TruckoRig" must not
 * clip or lose the trailing "g" on narrow phones or at large font scales.
 * Header actions must remain on-screen and tappable.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeBrandTitleFitsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp")
    fun brandTitleFits_on360dpPhone() {
        assertBrandTitleFullyVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h800dp")
    fun brandTitleFits_on320dpPhone() {
        assertBrandTitleFullyVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp", fontScale = 1.5f)
    fun brandTitleFits_on360dpPhone_fontScale1_5() {
        assertBrandTitleFullyVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp", fontScale = 2.0f)
    fun brandTitleFits_on360dpPhone_fontScale2_0() {
        assertBrandTitleFullyVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h800dp", fontScale = 2.0f)
    fun brandTitleFits_on320dpPhone_fontScale2_0() {
        assertBrandTitleFullyVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w280dp-h800dp", fontScale = 1.3f)
    fun brandTitleFits_on280dpPhone_fontScale1_3() {
        assertBrandTitleFullyVisible()
    }

    private fun assertBrandTitleFullyVisible() {
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = false, dynamicColor = false) {
                HomeScreenTopBar(
                    welcomeName = "Demo Driver",
                    weekLabel = "",
                    filter = LoadFilter.THIS_WEEK,
                    openDrawer = {},
                    onSearchToggle = {},
                )
            }
        }

        val title = composeRule.onNodeWithText("TruckoRig")
        title.assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Menu").assertIsDisplayed().assertHasClickAction()
        composeRule.onNodeWithContentDescription("Only on this device")
            .assertIsDisplayed()
            .assertHasClickAction()
        composeRule.onNodeWithContentDescription("Search").assertIsDisplayed().assertHasClickAction()
        composeRule.onNodeWithContentDescription("Share").assertIsDisplayed().assertHasClickAction()

        val layouts = mutableListOf<TextLayoutResult>()
        val action = title.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
        assertTrue("missing text layout action", action != null)
        action?.invoke(layouts)
        assertTrue(layouts.isNotEmpty())
        val layout = layouts.first()
        assertEquals("TruckoRig", layout.layoutInput.text.text)
        assertEquals(1, layout.lineCount)
        assertEquals(
            "last letter of TruckoRig was clipped",
            9,
            layout.getLineEnd(0, visibleEnd = true),
        )

        val lastGlyph = layout.getBoundingBox(8)
        assertTrue(
            "trailing g ink ${lastGlyph.right} exceeds title width ${layout.size.width}",
            lastGlyph.right <= layout.size.width + 0.5f,
        )
        assertTrue("trailing g has no ink width", lastGlyph.width > 1f)

        val titleBounds = title.fetchSemanticsNode().boundsInRoot
        val lockBounds = composeRule.onNodeWithContentDescription("Only on this device")
            .fetchSemanticsNode()
            .boundsInRoot
        val shareBounds = composeRule.onNodeWithContentDescription("Share")
            .fetchSemanticsNode()
            .boundsInRoot
        val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot

        assertTrue(
            "TruckoRig overlaps the lock button: title=$titleBounds lock=$lockBounds",
            titleBounds.right <= lockBounds.left + 1f,
        )
        assertTrue(
            "share button is clipped: share=$shareBounds root=$rootBounds",
            shareBounds.right <= rootBounds.right + 1f && shareBounds.left >= rootBounds.left - 1f,
        )
        assertTrue(
            "share button lost width: $shareBounds",
            shareBounds.width >= 40f,
        )
    }
}
