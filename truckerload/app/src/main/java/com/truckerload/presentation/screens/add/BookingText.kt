package com.truckerload.presentation.screens.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.LoadReview
import com.truckerload.domain.parser.TimeWindowText
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.theme.BentoGlassTheme

/**
 * Broker and appointment times typed on Add/Edit (GB-137 area 1 #12). Stored as Load.broker,
 * Load.pickupWindow and Load.deliveryWindow; a window is "HH:mm" or "HH:mm-HH:mm" free text.
 */
data class BookingText(
    val broker: String = "",
    val pickupWindow: String = "",
    val deliveryWindow: String = "",
) {
    fun applyTo(load: Load): Load = load.copy(
        broker = clean(broker),
        pickupWindow = clean(pickupWindow),
        deliveryWindow = clean(deliveryWindow),
    )

    companion object {
        const val MAX_LENGTH = 80

        fun of(load: Load) = BookingText(
            load.broker.orEmpty(),
            load.pickupWindow.orEmpty(),
            load.deliveryWindow.orEmpty(),
        )

        fun fromReview(review: LoadReview?) = BookingText(
            review?.broker.orEmpty(),
            windowValue(review?.pickupWindow),
            windowValue(review?.deliveryWindow),
        )

        internal fun windowValue(window: TimeWindowText?): String =
            listOfNotNull(window?.start, window?.end).joinToString("-")

        private fun clean(text: String): String? = text.trim().take(MAX_LENGTH).ifBlank { null }
    }
}

@Composable
internal fun BookingFields(booking: BookingText, onChange: (BookingText) -> Unit, colors: TextFieldColors) {
    BookingTextField(booking.broker, R.string.add_load_broker, colors, Modifier.fillMaxWidth(), hint = false) {
        onChange(booking.copy(broker = it))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        BookingTextField(booking.pickupWindow, R.string.add_load_pickup_time, colors, Modifier.weight(1f)) {
            onChange(booking.copy(pickupWindow = it))
        }
        BookingTextField(booking.deliveryWindow, R.string.add_load_delivery_time, colors, Modifier.weight(1f)) {
            onChange(booking.copy(deliveryWindow = it))
        }
    }
}

@Composable
private fun BookingTextField(
    value: String,
    label: Int,
    colors: TextFieldColors,
    modifier: Modifier,
    hint: Boolean = true,
    onValue: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValue(it.take(BookingText.MAX_LENGTH)) },
        label = { Text(stringResource(label)) },
        placeholder = if (hint) {
            { Text(stringResource(R.string.add_load_time_window_hint)) }
        } else {
            null
        },
        modifier = modifier,
        singleLine = true,
        keyboardOptions = formKeyboard(KeyboardType.Text),
        keyboardActions = formKeyboardActions(),
        shape = RoundedCornerShape(BentoGlassTheme.CellRadius),
        colors = colors,
    )
}
