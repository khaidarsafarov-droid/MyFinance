package com.truckerload.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.theme.LocalBrandPalette

private val LogoRingWidth = 1.5.dp
private const val LOGO_GLYPH_PADDING_FRACTION = 0.04f

/**
 * Brand mark (shield: loads + diesel + money).
 *
 * Uses [ContentScale.Fit] inside a Midnight rounded plate with a thin gold
 * ring, so the shield stays centered and the tip is not clipped by the
 * corner radius. The plate follows the hero tokens in both themes and
 * matches the Midnight & Gold kit. This is the in-app mark only; the
 * launcher / store icon is unchanged.
 */
@Composable
fun AppBrandLogo(modifier: Modifier = Modifier, size: Dp = 96.dp, cornerRadius: Dp = 20.dp) {
    val brand = LocalBrandPalette.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val plate = remember(brand.heroStart, brand.heroEnd) {
        Brush.linearGradient(listOf(brand.heroStart, brand.heroEnd))
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(plate)
            .border(LogoRingWidth, brand.goldEnd, shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.app_logo),
            contentDescription = stringResource(R.string.home_brand_title),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .padding(size * LOGO_GLYPH_PADDING_FRACTION),
        )
    }
}
