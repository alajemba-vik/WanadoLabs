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
 * labs.
 */
const val USER_LAB_PREFIX = "user:"
