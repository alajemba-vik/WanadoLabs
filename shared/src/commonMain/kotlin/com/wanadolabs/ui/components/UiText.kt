package com.wanadolabs.ui.components

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Words a ViewModel or session wants shown, resolved only in the UI so they follow the app's
 * language. Most are a [Resource]; [Plain] carries text that is already final, such as a message
 * from a server or from the person's AI.
 */
sealed interface UiText {
    class Resource(val id: StringResource, vararg val args: Any) : UiText

    data class Plain(val text: String) : UiText

    companion object {
        /** The exception's own message when it has one, otherwise [fallback]. */
        fun of(error: Throwable, fallback: StringResource): UiText =
            error.message?.takeIf { it.isNotBlank() }?.let(::Plain) ?: Resource(fallback)
    }
}

/** The words to show. */
@Composable
fun UiText.resolve(): String =
    when (this) {
        is UiText.Resource -> stringResource(id, *args)
        is UiText.Plain -> text
    }
