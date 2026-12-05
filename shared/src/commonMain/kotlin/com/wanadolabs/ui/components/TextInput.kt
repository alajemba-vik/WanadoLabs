package com.wanadolabs.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * A labelled text box in the app's paper style. The label sits above, so it never hides what was
 * typed.
 */
@Composable
fun TextInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    password: Boolean = false,
    email: Boolean = false,
    error: String? = null,
    minLines: Int = 1,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    var reveal by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Dim.radiusSm)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (label.isNotEmpty()) Txt(label.uppercase(), Type.label, Ink.muted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            enabled = enabled,
            singleLine = minLines == 1,
            minLines = minLines,
            textStyle = Type.body.copy(color = if (enabled) Ink.ink else Ink.muted),
            cursorBrush = SolidColor(Ink.forest),
            visualTransformation =
                if (password && !reveal) PasswordVisualTransformation()
                else VisualTransformation.None,
            keyboardOptions =
                KeyboardOptions(
                    keyboardType =
                        when {
                            password -> KeyboardType.Password
                            email -> KeyboardType.Email
                            else -> KeyboardType.Text
                        }
                ),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = Dim.touch + 4.dp)
                        .clip(shape)
                        .background(Ink.paper)
                        .border(
                            if (focused || error != null) 2.dp else 1.5.dp,
                            when {
                                error != null -> Ink.bad
                                focused -> Ink.forest
                                else -> Ink.line
                            },
                            shape,
                        )
                        .padding(start = Space.md, end = if (password) Space.xs else Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = Space.md)) {
                        if (value.isEmpty() && placeholder.isNotEmpty())
                            Txt(placeholder, Type.body, Ink.muted.copy(alpha = 0.7f))
                        inner()
                    }
                    // Show or hide what was typed, like every sign-in form people already know.
                    if (password)
                        Box(
                            Modifier.size(40.dp)
                                .clip(CircleShape)
                                .clickable { reveal = !reveal }
                                .semantics {
                                    contentDescription =
                                        if (reveal) "Hide password" else "Show password"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            EyeIcon(open = !reveal, color = Ink.muted)
                        }
                }
            },
        )
        if (error != null) Txt(error, Type.caption, Ink.bad)
    }
}

/**
 * An eye; crossed out when the password is visible (tap to hide), plain when hidden (tap to show).
 */
@Composable
private fun EyeIcon(open: Boolean, color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        drawArc(
            color,
            200f,
            140f,
            false,
            Offset(w * 0.04f, h * 0.2f),
            Size(w * 0.92f, h * 0.9f),
            style = stroke,
        )
        drawArc(
            color,
            20f,
            140f,
            false,
            Offset(w * 0.04f, h * -0.1f),
            Size(w * 0.92f, h * 0.9f),
            style = stroke,
        )
        drawCircle(color, w * 0.14f, Offset(w / 2, h / 2))
        if (!open)
            drawLine(
                color,
                Offset(w * 0.15f, h * 0.15f),
                Offset(w * 0.85f, h * 0.85f),
                w * 0.09f,
                StrokeCap.Round,
            )
    }
}
