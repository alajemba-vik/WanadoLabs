package com.wanadolabs.data.model

import com.wanadolabs.core.json.ContentJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** The pack every other pack builds on: the catalog, part descriptions and reactions. */
const val CORE_PACK = "core"

/** The list of content packs on the server (manifest.json): what each holds and how to check it. */
@Serializable
data class PackManifest(val packs: List<PackInfo> = emptyList()) {
    fun pack(id: String): PackInfo? = packs.firstOrNull { it.id == id }
}

@Serializable
data class PackInfo(
    val id: String,
    val version: Int = 1,
    val bytes: Long = 0,
    val requires: List<String> = emptyList(),
    val files: List<PackFile> = emptyList(),
)

@Serializable data class PackFile(val path: String, val bytes: Long = 0, val sha256: String = "")

/** The workshops, their chapters and their labs (catalog.json in the core pack). */
@Serializable
data class Catalog(val fields: List<WorkshopInfo> = emptyList()) {
    /** The workshops people can open; the others are listed but not ready yet. */
    val activeFields: List<WorkshopInfo>
        get() = fields.filter { it.active }

    /** Every catalog lab, in every workshop. */
    val labs: List<LabInfo>
        get() = fields.flatMap { it.labs }

    fun field(id: String): WorkshopInfo? = fields.firstOrNull { it.id == id }

    fun lab(id: String): LabInfo? =
        labs.firstOrNull { it.id == id }
            ?: fields.firstNotNullOfOrNull { it.safety?.labs?.firstOrNull { lab -> lab.id == id } }
}

/**
 * A workshop, such as Electronics or PC Hardware. In code and in the lab files a workshop is a
 * "field". The catalog's JSON key for [chapters] keeps its first name, "projects".
 */
@Serializable
data class WorkshopInfo(
    val id: String,
    val title: String = "",
    val blurb: String = "",
    val active: Boolean = false,
    val cover: String = "",
    @SerialName("projects") val chapters: List<ChapterInfo> = emptyList(),
    /** Chapter zero is a prerequisite, not part of scored workshop progress. */
    val safety: ChapterInfo? = null,
) {
    val labs: List<LabInfo>
        get() = chapters.flatMap { it.labs }

    /** Where the chapter holding [labId] sits in [chapters], or null when no chapter holds it. */
    fun chapterIndexOf(labId: String): Int? =
        chapters.indexOfFirst { chapter -> chapter.labs.any { it.id == labId } }.takeIf { it >= 0 }

    /** The chapter holding [labId], if any. */
    fun chapterOf(labId: String): ChapterInfo? = chapterIndexOf(labId)?.let(chapters::get)
}

/** A chapter: a group of labs delivered in one pack. */
@Serializable
data class ChapterInfo(
    val id: String,
    val title: String = "",
    val blurb: String = "",
    val pack: String = "",
    val labs: List<LabInfo> = emptyList(),
)

/** Labs in the order a learner meets them on the path. */
fun List<LabInfo>.inPathOrder(): List<LabInfo> = sortedBy { it.order }

/** One lab. [pack] is the chapter's pack, filled in when the catalog is read. */
@Serializable
data class LabInfo(
    val id: String,
    val order: Int = 0,
    val title: String = "",
    val activity: String = "",
    @Transient val pack: String = "",
    val file: String = "",
    @Transient val induction: Boolean = false,
)

/**
 * What a part is and does, for its info card. [type] is the part type the description belongs to.
 */
@Serializable
data class PartText(
    @Transient val type: String = "",
    val name: String = "",
    val short: String = "",
    val long: String = "",
    val cutaway: String = "",
)

fun parseManifest(text: String): PackManifest = ContentJson.decodeFromString(text)

fun parseCatalog(text: String): Catalog {
    val catalog = ContentJson.decodeFromString<Catalog>(text)
    // Each lab is delivered in its chapter's pack.
    return catalog.copy(
        fields =
            catalog.fields.map { field ->
                field.copy(
                    chapters =
                        field.chapters.map { chapter ->
                            chapter.copy(labs = chapter.labs.map { it.copy(pack = chapter.pack) })
                        },
                    safety =
                        field.safety?.let { chapter ->
                            chapter.copy(
                                labs =
                                    chapter.labs.map {
                                        it.copy(pack = chapter.pack, induction = true)
                                    }
                            )
                        },
                )
            }
    )
}

fun parsePartTexts(text: String): Map<String, PartText> =
    ContentJson.decodeFromString<Map<String, PartText>>(text).mapValues { (type, part) ->
        part.copy(type = type)
    }

fun parseStringMap(text: String): Map<String, String> = ContentJson.decodeFromString(text)
