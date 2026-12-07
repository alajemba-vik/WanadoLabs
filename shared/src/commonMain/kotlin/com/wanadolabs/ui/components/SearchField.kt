package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.search_clear

/** A search control, distinguished from form fields by its leading glyph and clear action. */
@Composable
fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier =
            modifier
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = hint },
        singleLine = true,
        textStyle = Type.body.copy(color = Ink.ink),
        cursorBrush = SolidColor(Ink.brand),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = Dim.iconButton)
                    .clip(CircleShape)
                    .background(Ink.surfaceMuted)
                    .then(
                        if (focused) Modifier.border(Border.focus, Ink.brand, CircleShape)
                        else Modifier
                    )
                    .padding(start = Space.md, end = Space.xs),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(Glyph.Search, Dim.icon, Ink.muted)
                Box(Modifier.weight(1f).padding(vertical = Space.sm)) {
                    if (value.isEmpty()) Txt(hint, Type.body, Ink.muted)
                    inner()
                }
                if (value.isNotEmpty())
                    CloseButton(stringResource(Res.string.search_clear), { onChange("") })
            }
        },
    )
}
