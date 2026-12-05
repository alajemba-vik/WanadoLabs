package com.wanadolabs.data.remote

import com.wanadolabs.bundledBytes
import com.wanadolabs.data.httpGet
import com.wanadolabs.data.model.PackInfo

/** Where pack files come from: a server, or the copy bundled in the app. */
interface PackSource {
    val bundled: Boolean

    suspend fun manifest(): String

    suspend fun file(pack: PackInfo, path: String): ByteArray
}

class RemotePackSource(baseUrl: String) : PackSource {
    private val base = baseUrl.trimEnd('/')
    override val bundled = false

    override suspend fun manifest(): String = httpGet("$base/manifest.json").decodeToString()

    override suspend fun file(pack: PackInfo, path: String): ByteArray =
        httpGet("$base/${pack.id}/${pack.version}/$path")
}

class BundledPackSource : PackSource {
    override val bundled = true

    override suspend fun manifest(): String =
        bundledBytes("files/packs/manifest.json").decodeToString()

    override suspend fun file(pack: PackInfo, path: String): ByteArray =
        bundledBytes("files/packs/${pack.id}/${pack.version}/$path")
}
