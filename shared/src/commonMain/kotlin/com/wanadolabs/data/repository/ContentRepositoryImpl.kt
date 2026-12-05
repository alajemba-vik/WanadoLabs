package com.wanadolabs.data.repository

import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.cacheIsPersistent
import com.wanadolabs.data.cacheRead
import com.wanadolabs.data.cacheWrite
import com.wanadolabs.data.decodeImage
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.Catalog
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.model.PackManifest
import com.wanadolabs.data.model.PartText
import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.model.parseManifest
import com.wanadolabs.data.model.parsePartTexts
import com.wanadolabs.data.model.parseStringMap
import com.wanadolabs.data.remote.PackSource
import com.wanadolabs.utils.Sha256
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The only way the app reaches lab content. Hides whether a file is bundled, cached or downloaded.
 * With a server [source] and a [bundled] copy, a pack whose version matches the bundled one is read
 * from the app itself (instant, works offline); only new or updated packs are downloaded. If the
 * server and the cache are both out of reach, the bundled copy is used as is.
 */
class ContentRepositoryImpl(
    private var source: PackSource,
    private val bundled: PackSource?,
    private val prefs: PreferencesManager,
) : ContentRepository {
    override var manifest: PackManifest? = null
        private set

    private var bundledManifest: PackManifest? = null
    override var catalog: Catalog? = null
        private set

    private val readyThisSession = HashSet<String>()
    private val images = HashMap<String, ImageBitmap?>()

    /**
     * Loads the manifest and the catalog. Returns false when neither the network nor the cache has
     * them.
     */
    override suspend fun load(): Boolean {
        if (bundled != null && bundledManifest == null)
            bundledManifest =
                try {
                    parseManifest(bundled.manifest())
                } catch (e: Exception) {
                    null
                }
        // A slow network must not hold the app on its loading screen: after a few seconds the saved
        // (or bundled) manifest is used, and the server is asked again on the next launch.
        val text =
            try {
                (if (source.bundled) source.manifest()
                    else
                        withTimeoutOrNull(MANIFEST_TIMEOUT_MS) { source.manifest() }
                            ?: throw PackException("slow"))
                    .also {
                        if (!source.bundled) cacheWrite("manifest.json", it.encodeToByteArray())
                    }
            } catch (e: Exception) {
                cacheRead("manifest.json")?.decodeToString()
                    ?: bundled?.let { b ->
                        try {
                            b.manifest().also { source = b }
                        } catch (e2: Exception) {
                            null
                        }
                    }
                    ?: return false
            }
        manifest =
            try {
                parseManifest(text)
            } catch (e: Exception) {
                return false
            }
        return try {
            ensure("core")
            catalog = parseCatalog(text("core", "catalog.json") ?: return false)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun pack(id: String): PackInfo? = manifest?.pack(id)

    /** True when this exact pack version ships inside the app, so nothing needs downloading. */
    private fun inBundle(p: PackInfo): Boolean =
        bundled != null && bundledManifest?.pack(p.id)?.version == p.version

    override fun isReady(packId: String): Boolean {
        val p = pack(packId) ?: return false
        if (source.bundled || inBundle(p)) return true
        if (!p.requires.all { isReady(it) }) return false
        return if (cacheIsPersistent) prefs.getString("pack.$packId") == p.version.toString()
        else packId in readyThisSession
    }

    /**
     * The packs [packId] needs that are not on the device yet, itself last. Empty when it is ready.
     */
    override fun missing(packId: String): List<PackInfo> {
        val out = ArrayList<PackInfo>()
        fun visit(id: String) {
            val p = pack(id) ?: return
            if (isReady(id) || out.any { it.id == id }) return
            p.requires.forEach(::visit)
            out.add(p)
        }
        visit(packId)
        return out
    }

    /** Bytes still to download before [packId] can be opened (0 when it is ready). */
    override fun downloadSize(packId: String): Long = missing(packId).sumOf { it.bytes }

    /**
     * Downloads a pack and what it requires, checking every file. [onProgress] gets the bytes done
     * and the bytes in total. Files already saved by an earlier, interrupted attempt are kept, so
     * trying again resumes rather than starting over. Cancelling the calling coroutine stops the
     * download.
     */
    override suspend fun ensure(packId: String, onProgress: (done: Long, total: Long) -> Unit) {
        pack(packId) ?: throw PackException("Unknown pack '$packId'")
        val todo = missing(packId)
        val total = todo.sumOf { it.bytes }
        var done = 0L
        for (p in todo) {
            for (f in p.files) {
                val k = key(p, f.path)
                val saved =
                    cacheRead(k)?.takeIf { f.sha256.isEmpty() || Sha256.hex(it) == f.sha256 }
                if (saved == null) {
                    var bytes: ByteArray? = null
                    var attempt = 0
                    while (bytes == null && attempt++ < 3) {
                        val got =
                            try {
                                source.file(p, f.path)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                null
                            }
                        if (got != null && (f.sha256.isEmpty() || Sha256.hex(got) == f.sha256))
                            bytes = got
                    }
                    if (bytes == null)
                        throw PackException(
                            "The download stopped. Check your connection and try again."
                        )
                    cacheWrite(k, bytes)
                }
                done += f.bytes
                onProgress(done, total)
            }
            readyThisSession.add(p.id)
            if (cacheIsPersistent) prefs.putString("pack.${p.id}", p.version.toString())
        }
        onProgress(total, total)
    }

    /**
     * Quietly brings packs the person already downloaded up to their latest version, so an update
     * never stands between them and a mission they have played before. Failures are ignored; the
     * pack is then downloaded when it is next opened.
     */
    override suspend fun updateInstalled() {
        if (source.bundled || !cacheIsPersistent) return
        for (p in manifest?.packs.orEmpty()) {
            val had = prefs.getString("pack.${p.id}") ?: continue
            if (had != p.version.toString() && !inBundle(p))
                try {
                    ensure(p.id)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {}
        }
    }

    companion object {
        const val MANIFEST_TIMEOUT_MS = 5_000L
    }

    private fun key(p: PackInfo, path: String) = "${p.id}/${p.version}/$path"

    override suspend fun bytes(packId: String, path: String): ByteArray? {
        val p = pack(packId) ?: return null
        if (p.files.none { it.path == path }) return null
        return try {
            when {
                source.bundled -> source.file(p, path)
                inBundle(p) -> bundled!!.file(p, path)
                else -> cacheRead(key(p, path))
            }
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun text(packId: String, path: String): String? =
        bytes(packId, path)?.decodeToString()

    /**
     * A decoded picture, or null if the pack does not have it yet (callers then draw a
     * placeholder).
     */
    override suspend fun image(packId: String, path: String): ImageBitmap? {
        val k = "$packId/$path"
        if (k in images) return images[k]
        val img =
            bytes(packId, path)?.let {
                try {
                    decodeImage(it)
                } catch (e: Exception) {
                    null
                }
            }
        images[k] = img
        return img
    }

    override fun releaseImages() = images.clear()

    /**
     * Looks for a picture in every pack that is ready, for content shared across projects (part
     * cutaways).
     */
    override suspend fun findImage(path: String): ImageBitmap? {
        for (p in manifest?.packs.orEmpty()) if (isReady(p.id) && p.files.any { it.path == path })
            return image(p.id, path)
        return null
    }

    override suspend fun lab(info: LabInfo): LabSpec =
        parseLab(
            text(info.pack, info.file) ?: throw PackException("Lab file ${info.file} is missing")
        )

    override suspend fun reactions(fieldId: String): Map<String, String> =
        text("core", "fields/$fieldId/reactions.json")?.let { parseStringMap(it) } ?: emptyMap()

    override suspend fun partTexts(fieldId: String): Map<String, PartText> =
        text("core", "fields/$fieldId/parts.json")?.let { parsePartTexts(it) } ?: emptyMap()
}
