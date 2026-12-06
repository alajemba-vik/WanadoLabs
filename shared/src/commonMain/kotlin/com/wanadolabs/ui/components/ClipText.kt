package com.wanadolabs.ui.components

import androidx.compose.ui.platform.ClipEntry

/** [text] as a clipboard entry, made the way each platform's clipboard takes plain text. */
expect fun plainTextClip(text: String): ClipEntry
