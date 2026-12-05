package com.wanadolabs.data.model

import kotlinx.serialization.Serializable

/**
 * One lab a person made. [json] is the whole lab file, exactly as the lab runner reads it. [blurb]
 * is the person's own description for its card and [picture] its card picture (base64 JPEG), both
 * optional. [updatedAt] is in milliseconds since 1970.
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
)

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
