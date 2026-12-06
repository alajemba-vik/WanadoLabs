package com.wanadolabs

import com.wanadolabs.data.model.parseManifest
import java.io.File

/** The content packs on disk (firebase/public/packs), for tests that read the real labs. */
object TestPacks {
    val root: File by lazy {
        listOfNotNull(
                System.getenv("WANADO_PACKS"),
                "firebase/public/packs",
                "../firebase/public/packs",
                "../../firebase/public/packs",
            )
            .map { File(it) }
            .firstOrNull { it.isDirectory }
            ?: error("Content packs folder not found. Set WANADO_PACKS.")
    }

    /** A file under the packs folder, such as `core/1/catalog.json`, as text. */
    fun text(path: String): String = File(root, path).readText()

    private val manifest by lazy { parseManifest(text("manifest.json")) }

    /** Reads a file from the manifest's current version of a pack. */
    fun current(pack: String, path: String): String =
        text("$pack/${checkNotNull(manifest.pack(pack)).version}/$path")

    /** Every current lab file; historical pinned content is not checked with the new engine. */
    fun labFiles(): List<File> =
        manifest.packs
            .flatMap { pack ->
                pack.files
                    .filter { it.path.startsWith("labs/") && it.path.endsWith(".json") }
                    .map { File(root, "${pack.id}/${pack.version}/${it.path}") }
            }
            .sortedBy { it.path }
}
