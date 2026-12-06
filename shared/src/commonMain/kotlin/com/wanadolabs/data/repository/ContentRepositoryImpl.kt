package com.wanadolabs.data.repository

import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.CORE_PACK
import com.wanadolabs.data.model.Catalog
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PackFile
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.model.PackManifest
import com.wanadolabs.data.model.PartText
import com.wanadolabs.data.model.parseCatalog
import com.wanadolabs.data.model.parseManifest
import com.wanadolabs.data.model.parsePartTexts
import com.wanadolabs.data.model.parseStringMap
import com.wanadolabs.data.packCacheIsPersistent
import com.wanadolabs.data.packCacheRead
import com.wanadolabs.data.packCacheWrite
import com.wanadolabs.data.remote.MANIFEST
import com.wanadolabs.data.remote.PackSource
import com.wanadolabs.utils.Sha256
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * The only way the app reaches lab content. Hides whether a file is bundled, cached or downloaded.
 * With a server [source] and a [bundled] copy, a pack whose version matches the bundled one is read
 * from the app itself (instant, works offline); only new or updated packs are downloaded. If the
 * server and the cache are both out of reach, the bundled copy is used as is.
 */
class ContentRepositoryImpl(
    private var source: PackSource,
    private val bundled: PackSource,
    private val prefs: PreferencesManager,
) : ContentRepository {
    override var manifest: PackManifest? = null
        private set

    private var bundledManifest: PackManifest? = null
    override var catalog: Catalog? = null
        private set

    /** Packs downloaded this session, for platforms whose cache does not outlive it. */
    private val readyThisSession = HashSet<String>()
    private val images = HashMap<String, ImageBitmap?>()

    override suspend fun load(): Boolean {
        if (bundledManifest == null) bundledManifest = attempt { parseManifest(bundled.manifest()) }
        val text = currentManifest() ?: return false
        manifest = attempt { parseManifest(text) } ?: return false
        return attempt {
            ensure(CORE_PACK)
            catalog = parseCatalog(text(CORE_PACK, CATALOG) ?: return false)
            true
        } ?: false
    }

    /**
     * The newest manifest within reach: the server's, else the one saved last time, else the
     * bundled one (and then packs come from the app for the rest of the session). A slow network
     * must not hold the app on its loading screen: after [MANIFEST_TIMEOUT] the saved or bundled
     * manifest is used, and the server is asked again on the next launch.
     */
    private suspend fun currentManifest(): String? {
        if (source.bundled) return attempt { source.manifest() }
        val fromServer = attempt { withTimeoutOrNull(MANIFEST_TIMEOUT) { source.manifest() } }
        if (fromServer != null) {
            // Saving it is only for the next offline launch; failing to is no reason to stop.
            attempt { packCacheWrite(MANIFEST, fromServer.encodeToByteArray()) }
            return fromServer
        }
        packCacheRead(MANIFEST)?.let {
            return it.decodeToString()
        }
        return attempt { bundled.manifest() }?.also { source = bundled }
    }

    override fun pack(id: String): PackInfo? = manifest?.pack(id)

    /** True when this exact pack version ships inside the app, so nothing needs downloading. */
    private fun inBundle(pack: PackInfo): Boolean =
        bundledManifest?.pack(pack.id)?.version == pack.version

    override fun isReady(packId: String): Boolean {
        val pack = pack(packId) ?: return false
        if (source.bundled || inBundle(pack)) return true
        if (!pack.requires.all { isReady(it) }) return false
        return if (packCacheIsPersistent) savedVersion(packId) == pack.version.toString()
        else packId in readyThisSession
    }

    /**
     * The packs [packId] needs that are not on the device yet, itself last. Empty when it is ready.
     */
    override fun missing(packId: String): List<PackInfo> {
        val out = ArrayList<PackInfo>()
        fun visit(id: String) {
            val pack = pack(id) ?: return
            if (isReady(id) || out.any { it.id == id }) return
            pack.requires.forEach(::visit)
            out.add(pack)
        }
        visit(packId)
        return out
    }

    override fun downloadSize(packId: String): Long = missing(packId).sumOf { it.bytes }

    /**
     * Downloads a pack and what it requires, checking every file. [onProgress] gets the bytes done
     * and the bytes in total. Files already saved by an earlier, interrupted attempt are kept, so
     * trying again resumes rather than starting over. Cancelling the calling coroutine stops the
     * download.
     */
    override suspend fun ensure(packId: String, onProgress: (done: Long, total: Long) -> Unit) {
        pack(packId) ?: throw PackException(PackProblem.UNKNOWN_PACK, packId)
        val todo = missing(packId)
        val total = todo.sumOf { it.bytes }
        var done = 0L
        for (pack in todo) {
            for (file in pack.files) {
                val key = cacheKey(pack, file.path)
                val saved = packCacheRead(key)?.takeIf { file.matches(it) }
                if (saved == null) packCacheWrite(key, download(pack, file))
                done += file.bytes
                onProgress(done, total)
            }
            readyThisSession.add(pack.id)
            if (packCacheIsPersistent) prefs.putString(versionKey(pack.id), pack.version.toString())
        }
        onProgress(total, total)
    }

    /** One file, tried up to [DOWNLOAD_ATTEMPTS] times until it arrives whole. */
    private suspend fun download(pack: PackInfo, file: PackFile): ByteArray {
        repeat(DOWNLOAD_ATTEMPTS) {
            val bytes = attempt { source.file(pack, file.path) }
            if (bytes != null && file.matches(bytes)) return bytes
        }
        throw PackException(PackProblem.DOWNLOAD_STOPPED)
    }

    /**
     * True when [bytes] are this file as published (files listed without a checksum always are).
     */
    private fun PackFile.matches(bytes: ByteArray) = sha256.isEmpty() || Sha256.hex(bytes) == sha256

    /**
     * Quietly brings packs the person already downloaded up to their latest version, so an update
     * never stands between them and a lab they have played before. A pack that fails is downloaded
     * when it is next opened instead.
     */
    override suspend fun updateInstalled() {
        if (source.bundled || !packCacheIsPersistent) return
        for (pack in manifest?.packs.orEmpty()) {
            val had = savedVersion(pack.id) ?: continue
            if (had != pack.version.toString() && !inBundle(pack)) attempt { ensure(pack.id) }
        }
    }

    override suspend fun bytes(packId: String, path: String): ByteArray? {
        val pack = pack(packId) ?: return null
        if (pack.files.none { it.path == path }) return null
        return attempt {
            when {
                source.bundled -> source.file(pack, path)
                inBundle(pack) -> bundled.file(pack, path)
                else -> packCacheRead(cacheKey(pack, path))
            }
        }
    }

    override suspend fun text(packId: String, path: String): String? =
        bytes(packId, path)?.decodeToString()

    /**
     * A decoded picture, or null if the pack does not have it yet (callers then draw a
     * placeholder).
     */
    override suspend fun image(packId: String, path: String): ImageBitmap? {
        val key = "$packId/$path"
        if (key in images) return images[key]
        val image = bytes(packId, path)?.let { attempt { it.decodeToImageBitmap() } }
        images[key] = image
        return image
    }

    /**
     * Looks for a picture in every pack that is ready, for content shared across chapters (part
     * cutaways).
     */
    override suspend fun findImage(path: String): ImageBitmap? {
        val pack =
            manifest?.packs.orEmpty().firstOrNull { pack ->
                isReady(pack.id) && pack.files.any { it.path == path }
            } ?: return null
        return image(pack.id, path)
    }

    override suspend fun lab(info: LabInfo): LabSpec =
        parseLab(
            text(info.pack, info.file)
                ?: throw PackException(PackProblem.LAB_FILE_MISSING, info.file)
        )

    override suspend fun reactions(fieldId: String): Map<String, String> =
        text(CORE_PACK, "fields/$fieldId/$REACTIONS")?.let(::parseStringMap).orEmpty()

    override suspend fun partTexts(fieldId: String): Map<String, PartText> =
        text(CORE_PACK, "fields/$fieldId/$PARTS")?.let(::parsePartTexts).orEmpty()

    private fun cacheKey(pack: PackInfo, path: String) = "${pack.id}/${pack.version}/$path"

    private fun versionKey(packId: String) = "$PREF_PACK_VERSION$packId"

    private fun savedVersion(packId: String) = prefs.getString(versionKey(packId))

    /**
     * Content is optional at every step here: a missing or broken file means "not available", and
     * the caller shows a placeholder or falls back. Cancellation still stops the work.
     */
    private inline fun <T> attempt(block: () -> T): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            // Not only Exception: on the web a failed fetch arrives as an Error ("Fail to fetch"),
            // and it must fall back to the saved or bundled packs like any other failure.
            null
        }

    private companion object {
        val MANIFEST_TIMEOUT = 5.seconds
        const val DOWNLOAD_ATTEMPTS = 3
        const val CATALOG = "catalog.json"
        const val REACTIONS = "reactions.json"
        const val PARTS = "parts.json"
        /** The pack version on the device, so an update is noticed. */
        const val PREF_PACK_VERSION = "pack."
    }
}
