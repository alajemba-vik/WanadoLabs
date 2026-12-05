package com.wanadolabs.ui.screens.account.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Type

/**
 * The first text field a session shows is slow to build on iOS: the text-input machinery loads
 * then, and tapping Sign in froze the page for a moment while it did. One invisible, disabled field
 * built just after the page appears does that work early, so the form opens straight away.
 */
@Composable
fun WarmTextInput() {
    var warm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        warm = true
    }
    if (warm)
        Box(Modifier.size(1.dp).alpha(0f).clearAndSetSemantics {}) {
            BasicTextField("", {}, enabled = false, textStyle = Type.body)
        }
}
