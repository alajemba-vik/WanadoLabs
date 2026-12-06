package com.wanadolabs.ui.components

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Words a ViewModel or session wants shown, resolved only in the UI so they follow the app's
 * language. Most are a [Resource]; a [Plural] picks its form by a count; [Plain] carries text that
 * is already final, such as a message from a server or from the person's AI.
 */
sealed interface UiText {
    class Resource(val id: StringResource, vararg val args: Any) : UiText

    /** A plural string in the form for [count], filled in with [args]. */
    class Plural(val id: PluralStringResource, val count: Int, vararg val args: Any) : UiText

    data class Plain(val text: String) : UiText

    companion object {
        /**
         * The words for a typed failure from the data layer; for any other error its own message
         * when it has one, otherwise [fallback].
         */
        fun of(error: Throwable, fallback: StringResource): UiText =
            dataProblemWords(error)
                ?: error.message?.takeIf { it.isNotBlank() }?.let(::Plain)
                ?: Resource(fallback)
    }
}

/** The words to show. */
@Composable
fun UiText.resolve(): String =
    when (this) {
        // An argument may itself be words to resolve, such as a title inside "%1$s · rematch".
        is UiText.Resource ->
            stringResource(id, *args.map { if (it is UiText) it.resolve() else it }.toTypedArray())
        is UiText.Plural -> pluralStringResource(id, count, *args)
        is UiText.Plain -> text
    }
