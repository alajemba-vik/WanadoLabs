package com.wanadolabs.data.model

import kotlinx.serialization.Serializable

/**
 * One lab a person made. [title] is blank when the server copy has none; the screens then call it
 * an untitled lab. [json] is the whole lab file, exactly as the lab runner reads it. [blurb] is the
 * person's own description for its card and [picture] its card picture (base64 JPEG), both
 * optional. [updatedAt] is in milliseconds since 1970. [communityLabId] is the community lab it was
 * shared as (com.wanadolabs.data.community.PublishingRepository), or null when it never was; only
 * publishing sets it, and saving the lab keeps it.
 */
@Serializable
data class UserLab(
    val id: String,
    val title: String,
    val field: String,
    val activity: String,
    val json: String,
    val updatedAt: Long,
    val blurb: String = "",
    val picture: String = "",
    val communityLabId: String? = null,
)

/** Maximum editable description, shared with the community publication metadata. */
const val LAB_DESCRIPTION_MAX = 5000

/**
 * The parts of a saved lab the labs database limits in length, in characters. These values must
 * stay identical to `isValidLab` in firebase/firestore.rules, which refuses a longer lab outright.
 */
enum class SavedLabPart(val maxLength: Int) {
    TITLE(200),
    BLURB(LAB_DESCRIPTION_MAX),
    PICTURE(400_000),
    LAB_FILE(300_000);

    fun of(lab: UserLab): String =
        when (this) {
            TITLE -> lab.title
            BLURB -> lab.blurb
            PICTURE -> lab.picture
            LAB_FILE -> lab.json
        }
}

/** The first part of this lab too long for the labs database, or null when it can be saved. */
fun UserLab.oversizedPart(): SavedLabPart? =
    SavedLabPart.entries.firstOrNull { it.of(this).length > it.maxLength }

/** Saving failed before reaching the server because [part] is longer than the database accepts. */
class LabTooLargeException(val part: SavedLabPart) :
    Exception("The lab's ${part.name.lowercase()} is longer than ${part.maxLength} characters.")

/**
 * Lab ids that start with this are the person's own labs (see UserLabsRepository), not catalog
 * labs. Build and read such ids with [userLabId], [UserLab.labId] and [savedLabIdOf].
 */
const val USER_LAB_PREFIX = "user:"

/** The id the app opens a saved lab by, from its id in the person's account. */
fun userLabId(savedId: String): String = USER_LAB_PREFIX + savedId

/** The id the app opens this lab by: its account id with the user-lab prefix. */
val UserLab.labId: String
    get() = userLabId(id)

/** Whether [labId] names one of the person's own labs rather than a catalog lab. */
fun isUserLabId(labId: String): Boolean = labId.startsWith(USER_LAB_PREFIX)

/** The account id behind a user lab's [labId], or null when [labId] is a catalog lab. */
fun savedLabIdOf(labId: String): String? =
    if (isUserLabId(labId)) labId.removePrefix(USER_LAB_PREFIX) else null
