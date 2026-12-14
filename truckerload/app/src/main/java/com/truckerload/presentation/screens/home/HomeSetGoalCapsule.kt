package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.theme.LocalBrandPalette

/** Gold "Set goal" capsule in the This week hero when no weekly goal is set yet. */
@Composable
@Suppress("MagicNumber")
internal fun HomeSetGoalCapsule(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = brand.primary,
        contentColor = brand.onPrimary,
        modifier = modifier
            .padding(top = 8.dp)
            .heightIn(min = 36.dp)
            .semantics { role = Role.Button },
    ) {
        Text(
            text = stringResource(R.string.home_set_goal_capsule),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
