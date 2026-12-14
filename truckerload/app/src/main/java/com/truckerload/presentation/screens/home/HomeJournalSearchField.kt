package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppShapes
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.AppTypography

/** Journal search: shown when the top-bar search icon is tapped, focused right away, with a clear/close ×. */
@Composable
internal fun HomeJournalSearchField(
    viewModel: HomeViewModel,
    placeholder: String,
    visibleWhenBlank: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    if (!visibleWhenBlank && query.isBlank()) return
    val cs = MaterialTheme.colorScheme
    val hint = AppTextFieldDefaults.hintColor()
    val input = AppTextFieldDefaults.inputColor()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(visibleWhenBlank) {
        if (visibleWhenBlank) runCatching { focusRequester.requestFocus() }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapes.Small,
        color = cs.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = query,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 16.dp)
                    .focusRequester(focusRequester),
                singleLine = true,
                textStyle = AppTypography.Body.copy(color = input),
                cursorBrush = SolidColor(AppTextFieldDefaults.cursorColor()),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(placeholder, style = AppTypography.Body.copy(color = hint))
                    }
                    inner()
                },
            )
            IconButton(
                onClick = {
                    viewModel.setSearchQuery("")
                    viewModel.setSearchExpanded(false)
                    keyboard?.hide()
                },
            ) {
                Icon(AppIcons.Close, contentDescription = stringResource(R.string.common_close))
            }
        }
    }
}
