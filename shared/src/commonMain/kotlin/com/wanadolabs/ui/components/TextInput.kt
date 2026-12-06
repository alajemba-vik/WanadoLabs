package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.input_hide_password
import wanadolabs.shared.generated.resources.input_show_password

/** What a [TextInput] holds: it picks the keyboard, and a password is hidden until revealed. */
enum class InputKind(val keyboard: KeyboardType) {
    Text(KeyboardType.Text),
    Email(KeyboardType.Email),
    Password(KeyboardType.Password),
}

/**
 * A labelled text box in the app's paper style. The label sits above, so it never hides what was
 * typed. It starts [minLines] tall and grows up to [maxLines], then scrolls; one line of each keeps
 * it to a single line. With [onDone], the keyboard's action key (and Enter) runs it, as the last
 * field of a form submits it.
 */
@Composable
fun TextInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    kind: InputKind = InputKind.Text,
    error: String? = null,
    minLines: Int = 1,
    maxLines: Int = if (minLines == 1) 1 else Int.MAX_VALUE,
    enabled: Boolean = true,
    onDone: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val password = kind == InputKind.Password
    var reveal by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Dim.radiusSm)
    val revealLabel =
        stringResource(
            if (reveal) Res.string.input_hide_password else Res.string.input_show_password
        )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (label.isNotEmpty()) Eyebrow(label)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            enabled = enabled,
            singleLine = maxLines == 1,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = Type.body.copy(color = if (enabled) Ink.ink else Ink.muted),
            cursorBrush = SolidColor(Ink.brand),
            visualTransformation =
                if (password && !reveal) PasswordVisualTransformation()
                else VisualTransformation.None,
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = kind.keyboard,
                    imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
                ),
            keyboardActions = KeyboardActions(onDone = onDone?.let { done -> { done() } }),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = FIELD_HEIGHT)
                        .clip(shape)
                        .background(Ink.paper)
                        .border(
                            if (focused || error != null) Border.focus else Border.outline,
                            when {
                                error != null -> Ink.bad
                                focused -> Ink.brand
                                else -> Ink.line
                            },
                            shape,
                        )
                        .padding(start = Space.md, end = if (password) Space.xs else Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = Space.md)) {
                        if (value.isEmpty() && placeholder.isNotEmpty())
                            Txt(placeholder, Type.body, PLACEHOLDER)
                        inner()
                    }
                    // Show or hide what was typed, like every sign-in form people already know.
                    if (password)
                        Box(
                            Modifier.size(REVEAL_BUTTON)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { reveal = !reveal }
                                .semantics { contentDescription = revealLabel },
                            contentAlignment = Alignment.Center,
                        ) {
                            GlyphIcon(if (reveal) Glyph.EyeOff else Glyph.Eye, EYE, Ink.muted)
                        }
                }
            },
        )
        if (error != null) Txt(error, Type.caption, Ink.bad)
    }
}

private val FIELD_HEIGHT = Dim.touch + Space.xs
private val REVEAL_BUTTON = 40.dp
private val EYE = 22.dp
private val PLACEHOLDER = Ink.muted.copy(alpha = .7f)
