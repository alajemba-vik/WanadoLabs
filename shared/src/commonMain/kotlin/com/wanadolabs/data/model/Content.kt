package com.wanadolabs.data.model

import com.wanadolabs.core.json.ContentJson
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
data class Catalog(val fields: List<FieldInfo> = emptyList()) {
    fun field(id: String): FieldInfo? = fields.firstOrNull { it.id == id }

    fun lab(id: String): LabInfo? = fields.flatMap { it.labs }.firstOrNull { it.id == id }
}

/** A workshop, such as Electronics or Build a PC. */
@Serializable
data class FieldInfo(
    val id: String,
    val title: String = "",
    val blurb: String = "",
    val active: Boolean = false,
    val cover: String = "",
    val projects: List<ProjectInfo> = emptyList(),
) {
    val labs: List<LabInfo>
        get() = projects.flatMap { it.labs }
}

/** A chapter: a group of labs delivered in one pack. */
@Serializable
data class ProjectInfo(
    val id: String,
    val title: String = "",
    val blurb: String = "",
    val pack: String = "",
    val labs: List<LabInfo> = emptyList(),
)

/** One lab. [pack] is the chapter's pack, filled in when the catalog is read. */
@Serializable
data class LabInfo(
    val id: String,
    val order: Int = 0,
    val title: String = "",
    val activity: String = "",
    @Transient val pack: String = "",
    val file: String = "",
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
                    projects =
                        field.projects.map { project ->
                            project.copy(labs = project.labs.map { it.copy(pack = project.pack) })
                        }
                )
            }
    )
}

fun parsePartTexts(text: String): Map<String, PartText> =
    ContentJson.decodeFromString<Map<String, PartText>>(text).mapValues { (type, part) ->
        part.copy(type = type)
    }

fun parseStringMap(text: String): Map<String, String> = ContentJson.decodeFromString(text)
