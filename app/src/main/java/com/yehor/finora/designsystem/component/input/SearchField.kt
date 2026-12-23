package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * The one search input: single-line pill on `surfaceContainer` with a hairline border and a leading search
 * glyph. A clear button shows while [query] is not empty. The keyboard's search action calls [onSearch], or
 * drops focus when it is null. [capitalization] is for a field whose text may become a name. Focus requesters and similar behaviour go through [modifier].
 */
@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Unspecified,
) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    TextField(
        state = rememberSyncedTextFieldState(query, onQueryChange),
        modifier = modifier
            .fillMaxWidth()
            .border(hairline(MaterialTheme.finance.isDark), PillShape),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            { RoundIconButton(AppIcons.Close, stringResource(R.string.search_clear), { onQueryChange("") }) }
        } else {
            null
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = PillShape,
        keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = ImeAction.Search),
        onKeyboardAction = imeAction(onSearch ?: { focusManager.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceContainer,
            unfocusedContainerColor = scheme.surfaceContainer,
            disabledContainerColor = scheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            focusedPlaceholderColor = scheme.onSurfaceVariant,
            unfocusedPlaceholderColor = scheme.onSurfaceVariant,
            focusedLeadingIconColor = scheme.onSurfaceVariant,
            unfocusedLeadingIconColor = scheme.onSurfaceVariant,
        ),
    )
}
