package com.wanadolabs.data.remote.dto

import com.wanadolabs.core.lab.LabActivity
import com.wanadolabs.data.model.UserLab
import kotlinx.serialization.Serializable

/**
 * A saved lab as its Firestore document at users/{uid}/labs/{labId} stores it: the lab without its
 * id, which is the document's own. The field names are the ones `isValidLab` in
 * firebase/firestore.rules allows. [communityLabId] is absent until the lab is shared.
 */
@Serializable
data class UserLabDocument(
    val title: String = "",
    val field: String = "",
    val activity: String = LabActivity.DEFAULT.tag,
    val json: String = "",
    val updatedAt: Long = 0L,
    val blurb: String = "",
    val picture: String = "",
    val communityLabId: String? = null,
)

/** A lab as the document Firestore stores. */
fun UserLab.toDocument(): UserLabDocument =
    UserLabDocument(title, field, activity, json, updatedAt, blurb, picture, communityLabId)

/** The lab in the document with id [id], or null when it has no id or no lab file. */
fun UserLabDocument.toUserLab(id: String): UserLab? =
    if (id.isBlank() || json.isBlank()) null
    else UserLab(id, title, field, activity, json, updatedAt, blurb, picture, communityLabId)
