package com.wanadolabs.data.remote

import com.wanadolabs.bundledBytes
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.repository.PackException
import com.wanadolabs.data.repository.PackProblem
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import kotlin.time.Duration.Companion.seconds

/** Where pack files come from: a server, or the copy bundled in the app. */
interface PackSource {
    /** True for the copy inside the app, which needs no download and no cache. */
    val bundled: Boolean

    suspend fun manifest(): String

    suspend fun file(pack: PackInfo, path: String): ByteArray
}

/**
 * Packs on a web server, laid out as `<base>/manifest.json` and `<base>/<pack>/<version>/<path>`.
 */
class RemotePackSource(baseUrl: String, private val http: HttpClient) : PackSource {
    private val base = baseUrl.trimEnd('/')
    override val bundled = false

    override suspend fun manifest(): String = download("$base/$MANIFEST").decodeToString()

    override suspend fun file(pack: PackInfo, path: String): ByteArray =
        download("$base/${pack.id}/${pack.version}/$path")

    private suspend fun download(url: String): ByteArray {
        val response =
            http.send(url) {
                method = HttpMethod.Get
                timeout { requestTimeoutMillis = FILE_TIMEOUT.inWholeMilliseconds }
            }
        if (!response.status.isSuccess())
            throw PackException(PackProblem.HTTP_FAILED, url, response.status.value)
        return response.bodyAsBytes()
    }

    private companion object {
        /** A pack file is small; a download stuck longer than this is retried instead. */
        val FILE_TIMEOUT = 30.seconds
    }
}

/** The packs bundled with the app, under composeResources/files/packs. */
class BundledPackSource : PackSource {
    override val bundled = true

    override suspend fun manifest(): String = bundledBytes("files/packs/$MANIFEST").decodeToString()

    override suspend fun file(pack: PackInfo, path: String): ByteArray =
        bundledBytes("files/packs/${pack.id}/${pack.version}/$path")
}

/** The file that lists every pack, in both sources. */
const val MANIFEST = "manifest.json"
