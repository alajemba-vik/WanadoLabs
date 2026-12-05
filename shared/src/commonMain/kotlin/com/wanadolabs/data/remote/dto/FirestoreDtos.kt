package com.wanadolabs.data.remote.dto

import com.wanadolabs.core.lab.LabActivity
import com.wanadolabs.data.model.UserLab
import kotlinx.serialization.Serializable

/**
 * One Firestore field value. Firestore tags each value with its type; a saved lab only uses text
 * and whole numbers (whole numbers travel as text).
 */
@Serializable
data class FirestoreValueDto(val stringValue: String? = null, val integerValue: String? = null)

/** A Firestore document. [name] is its full path, ending in the document id; null when sending. */
@Serializable
data class FirestoreDocumentDto(
    val name: String? = null,
    val fields: Map<String, FirestoreValueDto> = emptyMap(),
)

/** One page of a collection listing. */
@Serializable
data class FirestoreListDto(
    val documents: List<FirestoreDocumentDto> = emptyList(),
    val nextPageToken: String = "",
)

/** The field names of a saved lab's document, written once for both directions. */
private object LabField {
    const val TITLE = "title"
    const val FIELD = "field"
    const val ACTIVITY = "activity"
    const val JSON = "json"
    const val UPDATED_AT = "updatedAt"
    const val BLURB = "blurb"
    const val PICTURE = "picture"
}

private fun text(value: String) = FirestoreValueDto(stringValue = value)

/** A lab as the document Firestore stores (its id goes in the address, not the body). */
fun UserLab.toFirestoreDocument(): FirestoreDocumentDto =
    FirestoreDocumentDto(
        fields =
            mapOf(
                LabField.TITLE to text(title),
                LabField.FIELD to text(field),
                LabField.ACTIVITY to text(activity),
                LabField.JSON to text(json),
                LabField.UPDATED_AT to FirestoreValueDto(integerValue = updatedAt.toString()),
                LabField.BLURB to text(blurb),
                LabField.PICTURE to text(picture),
            )
    )

/** The lab in a document, or null when the document has no id or no lab file. */
fun FirestoreDocumentDto.toUserLab(): UserLab? {
    val id = name.orEmpty().substringAfterLast('/')
    fun stringAt(key: String, default: String = "") = fields[key]?.stringValue ?: default
    val json = stringAt(LabField.JSON)
    if (id.isBlank() || json.isBlank()) return null
    return UserLab(
        id = id,
        title = stringAt(LabField.TITLE, "Untitled lab"),
        field = stringAt(LabField.FIELD),
        activity = stringAt(LabField.ACTIVITY, LabActivity.DEFAULT.tag),
        json = json,
        updatedAt = fields[LabField.UPDATED_AT]?.integerValue?.toLongOrNull() ?: 0L,
        blurb = stringAt(LabField.BLURB),
        picture = stringAt(LabField.PICTURE),
    )
}
