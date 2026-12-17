package com.truckerload.presentation.screens.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.geo.UsStates
import com.truckerload.presentation.components.TlOutlinedButton

/** Home state row: one tap opens the 50 states + DC list, with "Not set" on top (GB-137 area 4 #3). */
@Composable
internal fun HomeStateField(code: String, onPick: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val label = UsStates.label(code).ifBlank { stringResource(R.string.profile_home_state_unset) }
    TlOutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(stringResource(R.string.profile_home_state) + ": " + label)
    }
    if (open) {
        val unset = stringResource(R.string.profile_home_state_unset)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.profile_home_state)) },
            text = {
                LazyColumn {
                    item {
                        StateRow(unset) {
                            onPick("")
                            open = false
                        }
                    }
                    items(UsStates.all, key = { it.code }) { state ->
                        StateRow(state.name + " (" + state.code + ")") {
                            onPick(state.code)
                            open = false
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

@Composable
private fun StateRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}
