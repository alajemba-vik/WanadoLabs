package com.wanadolabs.data.identity

/**
 * The approved avatars: Puff-Puff and its cousins, drawn from the mascot art the app already has
 * (Puff-Puff's calm face, files/illustrations/puff-poses.png). Nobody uploads a picture, so no
 * avatar can show a face or anything unsuitable.
 *
 * Each cousin is Puff-Puff's blue turned [hueTurnDegrees] around the colour wheel. [id] is what a
 * profile stores; the rules accept exactly these ids (`avatarIds()` in firebase/firestore.rules,
 * checked by IdentityRulesMirrorTest). To add an avatar, add it here and to the rules, and deploy
 * the rules before the app that offers it.
 */
enum class Avatar(val id: String, val hueTurnDegrees: Float) {
    PUFF_PUFF("puff-puff", 0f),
    PUFF_ORANGE("puff-orange", 160f),
    PUFF_GREEN("puff-green", 260f),
    PUFF_YELLOW("puff-yellow", 200f),
    PUFF_PURPLE("puff-purple", 60f),
    PUFF_PINK("puff-pink", 100f),
    PUFF_RED("puff-red", 130f);

    companion object {
        /** The avatar stored as [id], or null for an id this version of the app doesn't know. */
        fun withId(id: String): Avatar? = entries.firstOrNull { it.id == id }
    }
}
