package com.wanadolabs.data.model

import com.wanadolabs.core.json.J
import com.wanadolabs.core.json.bool
import com.wanadolabs.core.json.int
import com.wanadolabs.core.json.num
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings

class PackFile(val path: String, val bytes: Long, val sha256: String)
class PackInfo(val id: String, val version: Int, val bytes: Long, val requires: List<String>, val files: List<PackFile>)
class PackManifest(val schema: Int, val packs: List<PackInfo>) {
    fun pack(id: String): PackInfo? = packs.firstOrNull { it.id == id }
}

fun parseManifest(text: String): PackManifest {
    val j = parseJson(text)
    return PackManifest(j["schema"].int(1), j["packs"]?.items.orEmpty().map { p ->
        PackInfo(p["id"].str(), p["version"].int(1), p["bytes"].num().toLong(), p["requires"].strings(),
            p["files"]?.items.orEmpty().map { PackFile(it["path"].str(), it["bytes"].num().toLong(), it["sha256"].str()) })
    })
}

class LabInfo(val id: String, val order: Int, val title: String, val activity: String, val pack: String, val file: String)
class ProjectInfo(val id: String, val title: String, val blurb: String, val pack: String, val labs: List<LabInfo>)
class FieldInfo(val id: String, val title: String, val blurb: String, val active: Boolean, val cover: String, val projects: List<ProjectInfo>) {
    val labs: List<LabInfo> get() = projects.flatMap { it.labs }
}
class Catalog(val fields: List<FieldInfo>) {
    fun field(id: String): FieldInfo? = fields.firstOrNull { it.id == id }
    fun lab(id: String): LabInfo? = fields.flatMap { it.labs }.firstOrNull { it.id == id }
}

fun parseCatalog(text: String): Catalog = Catalog(parseJson(text)["fields"]?.items.orEmpty().map { f ->
    FieldInfo(f["id"].str(), f["title"].str(), f["blurb"].str(), f["active"].bool(), f["cover"].str(), f["projects"]?.items.orEmpty().map { p ->
        val pack = p["pack"].str()
        ProjectInfo(p["id"].str(), p["title"].str(), p["blurb"].str(), pack, p["labs"]?.items.orEmpty().map { l ->
            LabInfo(l["id"].str(), l["order"].int(), l["title"].str(), l["activity"].str(), pack, l["file"].str())
        })
    })
})

class PartText(val type: String, val name: String, val short: String, val long: String, val cutaway: String)

fun parsePartTexts(text: String): Map<String, PartText> =
    parseJson(text).entries.mapValues { (k, v) -> PartText(k, v["name"].str(), v["short"].str(), v["long"].str(), v["cutaway"].str()) }

fun parseStringMap(text: String): Map<String, String> = parseJson(text).entries.mapValues { it.value.str() }
