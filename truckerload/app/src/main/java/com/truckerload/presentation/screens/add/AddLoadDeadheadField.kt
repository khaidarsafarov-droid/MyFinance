package com.truckerload.presentation.screens.add

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.truckerload.R
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.theme.BentoGlassTheme

/** Empty miles to the pickup, entered with the load (GB-137 area 1 #11). Optional, under More details. */
@Composable
internal fun DeadheadField(value: String, onValue: (String) -> Unit, colors: TextFieldColors) {
    val label = if (DisplayUnits.isMetric) {
        R.string.load_detail_deadhead_miles_label_km
    } else {
        R.string.load_detail_deadhead_miles_label
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(stringResource(label)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = formKeyboard(KeyboardType.Decimal),
        keyboardActions = formKeyboardActions(),
        shape = RoundedCornerShape(BentoGlassTheme.CellRadius),
        colors = colors,
    )
}
