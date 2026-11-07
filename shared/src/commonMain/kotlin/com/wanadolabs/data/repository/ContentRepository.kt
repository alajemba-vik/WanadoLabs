package com.wanadolabs.data.repository

import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.cacheIsPersistent
import com.wanadolabs.data.cacheRead
import com.wanadolabs.data.cacheWrite
import com.wanadolabs.data.decodeImage
import com.wanadolabs.data.model.Catalog
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.model.PackManifest
import com.wanadolabs.data.model.PartText
import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.model.parseManifest
import com.wanadolabs.data.model.parsePartTexts
import com.wanadolabs.data.model.parseStringMap
import com.wanadolabs.data.prefGet
import com.wanadolabs.data.prefSet
import com.wanadolabs.data.remote.PackSource
import com.wanadolabs.utils.Sha256

class PackException(message: String) : Exception(message)

/** The only way the app reaches lab content. Hides whether a file is bundled, cached or downloaded. */
class ContentRepository(private val source: PackSource) {
    var manifest: PackManifest? = null; private set
    var catalog: Catalog? = null; private set
    private val readyThisSession = HashSet<String>()
    private val images = HashMap<String, ImageBitmap?>()

    /** Loads the manifest and the catalog. Returns false when neither the network nor the cache has them. */
    suspend fun load(): Boolean {
        val text = try {
            source.manifest().also { if (!source.bundled) cacheWrite("manifest.json", it.encodeToByteArray()) }
        } catch (e: Exception) {
            cacheRead("manifest.json")?.decodeToString() ?: return false
        }
        manifest = try { parseManifest(text) } catch (e: Exception) { return false }
        return try {
            ensure("core") {}
            catalog = parseCatalog(text("core", "catalog.json") ?: return false)
            true
        } catch (e: Exception) { false }
    }

    fun pack(id: String): PackInfo? = manifest?.pack(id)

    fun isReady(packId: String): Boolean {
        val p = pack(packId) ?: return false
        if (source.bundled) return true
        if (!p.requires.all { isReady(it) }) return false
        return if (cacheIsPersistent) prefGet("pack.$packId") == p.version.toString() else packId in readyThisSession
    }

    /** Downloads a pack and what it requires, checking every file. [onProgress] gets 0..1. */
    suspend fun ensure(packId: String, onProgress: (Float) -> Unit) {
        val p = pack(packId) ?: throw PackException("Unknown pack '$packId'")
        if (source.bundled) { onProgress(1f); return }
        for (r in p.requires) if (!isReady(r)) ensure(r) {}
        if (isReady(packId)) { onProgress(1f); return }
        var done = 0L
        for (f in p.files) {
            var bytes: ByteArray? = null
            var attempt = 0
            while (bytes == null && attempt++ < 3) {
                val got = try { source.file(p, f.path) } catch (e: Exception) { null }
                if (got != null && (f.sha256.isEmpty() || Sha256.hex(got) == f.sha256)) bytes = got
            }
            if (bytes == null) throw PackException("Could not download ${f.path}. Check your connection and try again.")
            cacheWrite(key(p, f.path), bytes)
            done += f.bytes
            onProgress(if (p.bytes > 0) done.toFloat() / p.bytes else 1f)
        }
        readyThisSession.add(packId)
        if (cacheIsPersistent) prefSet("pack.$packId", p.version.toString())
        onProgress(1f)
    }

    private fun key(p: PackInfo, path: String) = "${p.id}/${p.version}/$path"

    suspend fun bytes(packId: String, path: String): ByteArray? {
        val p = pack(packId) ?: return null
        if (p.files.none { it.path == path }) return null
        return try { if (source.bundled) source.file(p, path) else cacheRead(key(p, path)) } catch (e: Exception) { null }
    }

    suspend fun text(packId: String, path: String): String? = bytes(packId, path)?.decodeToString()

    /** A decoded picture, or null if the pack does not have it yet (callers then draw a placeholder). */
    suspend fun image(packId: String, path: String): ImageBitmap? {
        val k = "$packId/$path"
        if (k in images) return images[k]
        val img = bytes(packId, path)?.let { try { decodeImage(it) } catch (e: Exception) { null } }
        images[k] = img
        return img
    }

    fun releaseImages() = images.clear()

    /** Looks for a picture in every pack that is ready, for content shared across projects (part cutaways). */
    suspend fun findImage(path: String): ImageBitmap? {
        for (p in manifest?.packs.orEmpty()) if (isReady(p.id) && p.files.any { it.path == path }) return image(p.id, path)
        return null
    }

    suspend fun lab(info: LabInfo): LabSpec = parseLab(text(info.pack, info.file) ?: throw PackException("Lab file ${info.file} is missing"))
    suspend fun reactions(fieldId: String): Map<String, String> = text("core", "fields/$fieldId/reactions.json")?.let { parseStringMap(it) } ?: emptyMap()
    suspend fun partTexts(fieldId: String): Map<String, PartText> = text("core", "fields/$fieldId/parts.json")?.let { parsePartTexts(it) } ?: emptyMap()
}
