package com.wanadolabs.ui.screens

import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.repository.AuthRepository
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_identity
import wanadolabs.shared.generated.resources.social_sign_in

/**
 * What a learner must do before taking part in challenges, leagues and invitations: sign in, then
 * set up a public identity (a name and a Puff-Puff), and then they are ready.
 */
enum class ParticipationStep(
    /** The button that takes them to the step, or null once they are ready (or still unknown). */
    val action: StringResource?,
) {
    /**
     * Not known yet: the page has not finished asking whether they are signed in. Its button keeps
     * its usual words and waits, so "Sign in" never flashes up for someone already signed in.
     */
    CHECKING(null),
    SIGN_IN(Res.string.social_sign_in),
    SET_UP_IDENTITY(Res.string.social_identity),
    READY(null);

    companion object {
        /** Where the signed-in (or not) learner stands; reads their profile when signed in. */
        suspend fun of(auth: AuthRepository, profiles: ProfileRepository): ParticipationStep =
            when {
                !auth.signedIn -> SIGN_IN
                profiles.ownProfile().getOrThrow() == null -> SET_UP_IDENTITY
                else -> READY
            }
    }
}
