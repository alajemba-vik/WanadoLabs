package com.wanadolabs.data.repository

import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.data.model.Catalog
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.model.PackManifest
import com.wanadolabs.data.model.PartText

/** Why a lab pack could not be had. The screens put each into words (strings_screens.xml). */
enum class PackProblem {
    /** The catalog names a pack the manifest doesn't list; the detail is its id. */
    UNKNOWN_PACK,
    /** A file never arrived whole, even after retries. */
    DOWNLOAD_STOPPED,
    /** A lab's file isn't in its pack; the detail is the file's path. */
    LAB_FILE_MISSING,
    /** The pack server refused a file; the detail is its address. */
    HTTP_FAILED,
}

/**
 * A lab pack could not be had because of [problem]. [status] is the HTTP status for
 * [PackProblem.HTTP_FAILED]; [detail] is what the problem names. The message is for logs only.
 */
class PackException(
    val problem: PackProblem,
    val detail: String = "",
    val status: Int? = null,
) : Exception(listOfNotNull(problem.name, status, detail.ifBlank { null }).joinToString(" "))

/**
 * The only way the app reaches lab content: workshops, labs, part descriptions and pictures. It
 * hides whether a file is bundled with the app, cached on the device or downloaded.
 */
interface ContentRepository {
    val manifest: PackManifest?
    val catalog: Catalog?

    /**
     * Loads the manifest and the catalog. Returns false when neither the network nor the cache has
     * them.
     */
    suspend fun load(): Boolean

    fun pack(id: String): PackInfo?

    fun isReady(packId: String): Boolean

    fun missing(packId: String): List<PackInfo>

    fun downloadSize(packId: String): Long

    /** Makes a pack and the packs it needs available, downloading what is missing. */
    suspend fun ensure(packId: String, onProgress: (done: Long, total: Long) -> Unit = { _, _ -> })

    /** Updates packs already on the device, in the background. */
    suspend fun updateInstalled()

    suspend fun bytes(packId: String, path: String): ByteArray?

    suspend fun text(packId: String, path: String): String?

    suspend fun image(packId: String, path: String): ImageBitmap?

    suspend fun findImage(path: String): ImageBitmap?

    suspend fun lab(info: LabInfo): LabSpec

    suspend fun reactions(fieldId: String): Map<String, String>

    suspend fun partTexts(fieldId: String): Map<String, PartText>
}
