package com.wanadolabs.data.remote

import com.wanadolabs.data.remote.dto.ErrorReplyDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Url
import kotlin.coroutines.cancellation.CancellationException

/**
 * The server at [host] could not be reached at all: no connection, a wrong address, or a timeout.
 * The screens put it into words; the message is for logs only.
 */
class NetworkException(val host: String) : Exception("Unreachable: $host")

/**
 * Sends a request. Each engine reports an unreachable server its own way; here every such failure
 * becomes one [NetworkException], so what people read is the same on every platform.
 */
suspend fun HttpClient.send(url: String, build: HttpRequestBuilder.() -> Unit): HttpResponse =
    try {
        request(url, build)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        // Throwable, not Exception: the web engine reports a failed fetch as an Error.
        throw NetworkException(Url(url).host)
    }

/**
 * The reply read as [T]. A reply that isn't the JSON expected (a proxy's error page, a service that
 * answers in another shape) throws what [unreadable] makes, not a parser's message.
 */
suspend inline fun <reified T> HttpResponse.bodyOr(unreadable: () -> Exception): T =
    try {
        body()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        throw unreadable()
    }

/** The `error.message` most services put in a failed reply, or "" when there is none. */
suspend fun HttpResponse.errorMessage(): String = runCatching {
    NetworkJson.decodeFromString<ErrorReplyDto>(bodyAsText()).message
}
    .getOrDefault("")

/**
 * Runs a network call as a [Result]. Unlike [runCatching], cancelling the calling coroutine still
 * cancels it instead of being reported as a failure.
 */
suspend inline fun <T> networkResult(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }
