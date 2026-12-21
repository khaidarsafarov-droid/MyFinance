package com.truckerload.presentation.screens.social

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.motion.DepthModalBottomSheet
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/**
 * "Edit profile" as a closable sheet (4#10): name and home state, with an explicit Close.
 * The old inline form could not be closed once opened.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileEditorSheet(
    uiState: ProfileUiState,
    homeState: String,
    onSaveName: (String, String) -> Unit,
    onPickHomeState: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val brand = LocalBrandPalette.current
    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = brand.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            ProfileSectionHeader(stringResource(R.string.profile_editing))
            ProfileNameSection(
                givenName = uiState.givenName,
                familyName = uiState.familyName,
                message = uiState.nameMessage,
                messageIsError = uiState.nameMessageIsError,
                onSave = onSaveName,
            )
            Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                HomeStateField(code = homeState, onPick = onPickHomeState)
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .height(48.dp),
            ) {
                Text(stringResource(R.string.common_close))
            }
        }
    }
}
