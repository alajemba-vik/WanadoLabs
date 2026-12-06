package com.wanadolabs.progression

import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.data.model.Catalog
import com.wanadolabs.data.model.ChapterInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.model.PackManifest
import com.wanadolabs.data.model.PartText
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.repository.ContentRepository

/**
 * Content with a catalog and a manifest but no files: what progression reads (which labs exist, and
 * each lab's pack version). Anything else is a mistake in the test.
 */
class CatalogOnlyContent(labIds: List<String>, packVersion: Int) : ContentRepository {
    override val manifest = PackManifest(listOf(PackInfo(PACK, packVersion)))
    override var catalog: Catalog? =
        Catalog(
            listOf(
                WorkshopInfo(
                    "electronics",
                    active = true,
                    chapters =
                        listOf(
                            ChapterInfo(
                                "p1",
                                pack = PACK,
                                labs = labIds.map { LabInfo(it, pack = PACK) },
                            )
                        ),
                )
            )
        )

    override fun pack(id: String): PackInfo? = manifest.pack(id)

    override suspend fun load() = true

    override fun isReady(packId: String) = true

    override fun missing(packId: String): List<PackInfo> = emptyList()

    override fun downloadSize(packId: String) = 0L

    override suspend fun ensure(packId: String, onProgress: (done: Long, total: Long) -> Unit) =
        Unit

    override suspend fun updateInstalled() = Unit

    override suspend fun bytes(packId: String, path: String): ByteArray? = unused()

    override suspend fun text(packId: String, path: String): String? = unused()

    override suspend fun image(packId: String, path: String): ImageBitmap? = unused()

    override suspend fun findImage(path: String): ImageBitmap? = unused()

    override suspend fun lab(info: LabInfo): LabSpec = unused()

    override suspend fun reactions(fieldId: String): Map<String, String> = unused()

    override suspend fun partTexts(fieldId: String): Map<String, PartText> = unused()

    private fun unused(): Nothing = error("Progression reads only the catalog and manifest")

    private companion object {
        const val PACK = "electronics-p1"
    }
}
