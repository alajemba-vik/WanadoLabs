package com.wanadolabs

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

    /** Every lab file in every pack, in a stable order. */
    fun labFiles(): List<File> =
        root
            .walkTopDown()
            .filter { it.isFile && it.parentFile?.name == "labs" && it.extension == "json" }
            .sortedBy { it.path }
            .toList()
}
