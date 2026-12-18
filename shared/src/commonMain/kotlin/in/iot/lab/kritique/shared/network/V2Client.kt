package `in`.iot.lab.kritique.shared.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlin.coroutines.coroutineContext

internal data class V2ClientConfig(
    val baseUrl: String,
    val appVersion: String,
    val platform: String,
    val language: String,
    val attemptTimeoutMillis: Long = 10_000,
    val requestTimeoutMillis: Long = 30_000,
    val allowInsecureLoopback: Boolean = false,
    val debug: Boolean = false,
)

internal sealed interface V2Result<out T> {
    data class Success<T>(val value: T) : V2Result<T>
    data class Failure(val error: AppError) : V2Result<Nothing>
}

internal fun <T : HttpClientEngineConfig> createV2Client(
    engineFactory: HttpClientEngineFactory<T>,
    config: V2ClientConfig,
    auth: V2Auth = V2Auth(),
    log: (String) -> Unit = {},
    configureEngine: T.() -> Unit = {},
): V2Client {
    val baseUrl = URLBuilder(config.baseUrl).apply {
        val isPrism = config.allowInsecureLoopback && protocol == URLProtocol.HTTP && host == "127.0.0.1"
        require(protocol == URLProtocol.HTTPS || isPrism) { "The v2 endpoint must use HTTPS" }
        require(host.isNotBlank() && user == null && password == null)
        require(encodedPath.trimEnd('/') == "/v2" && parameters.isEmpty() && fragment.isEmpty())
    }.build()
    require(config.attemptTimeoutMillis > 0 && config.requestTimeoutMillis > 0)
    val client = HttpClient(engineFactory) {
        engine(configureEngine)
        followRedirects = false
        expectSuccess = false
        install(ContentNegotiation) {
            json(transportJson)
        }
    }
    return V2Client(client, baseUrl, config, auth, log)
}

internal class V2Client(
    private val client: HttpClient,
    private val baseUrl: Url,
    private val config: V2ClientConfig,
    private val auth: V2Auth,
    private val log: (String) -> Unit,
) {
    suspend inline fun <reified T : Any> requestResource(
        method: HttpMethod,
        pathSegments: List<String>,
        query: Map<String, String> = emptyMap(),
        requestId: String? = null,
        body: JsonElement? = null,
    ): V2Result<T> = execute(request(method, pathSegments, query, requestId, body)) { response ->
        readResource<T>(response)
    }

    suspend fun requestNoContent(
        method: HttpMethod,
        pathSegments: List<String>,
        query: Map<String, String> = emptyMap(),
        requestId: String? = null,
        body: JsonElement? = null,
    ): V2Result<Unit> = execute(request(method, pathSegments, query, requestId, body)) { }

    fun forSession(expectedSession: TokenSession): SessionClient = SessionClient(this, expectedSession)

    internal class SessionClient(private val transport: V2Client, private val session: TokenSession) {
        suspend inline fun <reified T : Any> requestResource(
            method: HttpMethod,
            pathSegments: List<String>,
            query: Map<String, String> = emptyMap(),
        ): V2Result<T> = transport.execute(transport.request(method, pathSegments, query, null, null), session) {
            readResource<T>(it)
        }

        suspend fun requestNoContent(method: HttpMethod, pathSegments: List<String>): V2Result<Unit> =
            transport.execute(transport.request(method, pathSegments, emptyMap(), null, null), session) { response ->
                require(response.status == HttpStatusCode.NoContent)
            }
    }

    private suspend fun <T> execute(
        request: V2Request,
        expectedSession: TokenSession? = null,
        readSuccess: suspend (HttpResponse) -> T,
    ): V2Result<T> = withTimeoutOrNull(config.requestTimeoutMillis) {
        sendWithRecovery(request, expectedSession, readSuccess)
    } ?: V2Result.Failure(AppError.Offline)

    private suspend fun <T> sendWithRecovery(
        request: V2Request,
        expectedSession: TokenSession?,
        readSuccess: suspend (HttpResponse) -> T,
    ): V2Result<T> {
        var session = expectedSession
        var replayNext = false
        var retry = 0
        val canRetry = request.method in replayableMethods
        var canRefresh = canRetry && !request.isPublic
        while (true) {
            val lookup = if (request.isPublic) V2Result.Success(null) else credential(replayNext, session)
            if (lookup is V2Result.Failure) return lookup

            val token = (lookup as V2Result.Success).value
            session = token?.session
            val attempt = send(request, token, readSuccess)
            if (replayNext && attempt.result == V2Result.Failure(AppError.Unauthorized)) {
                coroutineContext.ensureActive()
                auth.onSessionRejected.reject(checkNotNull(session))
            }
            if (canRefresh && attempt.refreshable401) {
                canRefresh = false
                replayNext = true
                continue
            }

            replayNext = false
            if (!canRetry || !attempt.result.isTransportFailure() || retry == retryDelays.size) {
                return attempt.result
            }
            delay(retryDelays[retry++])
        }
    }

    private suspend fun credential(
        forceRefresh: Boolean,
        session: TokenSession?,
    ): V2Result<TokenLookup.Available> = try {
        coroutineContext.ensureActive()
        val current = auth.tokenProvider.idToken(forceRefresh, session)
        coroutineContext.ensureActive()
        when (current) {
            is TokenLookup.Available -> if (session == null || current.session === session) {
                V2Result.Success(current)
            } else {
                V2Result.Failure(AppError.Unauthorized)
            }
            TokenLookup.SignedOut -> V2Result.Failure(AppError.Unauthorized)
            TokenLookup.Offline -> V2Result.Failure(AppError.Offline)
            TokenLookup.Unavailable -> tokenAcquisitionFailure()
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: IOException) {
        V2Result.Failure(AppError.Offline)
    } catch (_: Exception) {
        tokenAcquisitionFailure()
    }

    private suspend fun <T> send(
        request: V2Request,
        credential: TokenLookup.Available?,
        readSuccess: suspend (HttpResponse) -> T,
    ): V2Attempt<T> = withTimeoutOrNull(config.attemptTimeoutMillis) {
        try {
            coroutineContext.ensureActive()
            val response = client.request(request.target) {
                method = request.method
                header(HttpHeaders.Accept, ContentType.Application.Json)
                header("X-App-Version", config.appVersion)
                header("X-Platform", config.platform)
                header(HttpHeaders.AcceptLanguage, config.language)
                request.requestId?.let { header("X-Request-Id", it) }
                credential?.let { bearerAuth(it.token) }
                request.body?.let {
                    contentType(ContentType.Application.Json)
                    setBody(it)
                }
            }
            request.logRoute?.let { log("${safeV2Method(request.method)} $it ${response.status.value}") }
            if (response.status.isSuccess()) {
                V2Attempt(V2Result.Success(readSuccess(response)))
            } else {
                val body = response.bodyAsText()
                V2Attempt(
                    V2Result.Failure(
                        mapHttpError(
                            response.status.value,
                            body,
                            response.headers["X-Request-Id"],
                            response.headers[HttpHeaders.RetryAfter],
                        ),
                    ),
                    refreshable401 = response.status == HttpStatusCode.Unauthorized && isUnauthorizedEnvelope(body),
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: IOException) {
            V2Attempt(V2Result.Failure(AppError.Offline))
        } catch (_: Exception) {
            V2Attempt(V2Result.Failure(AppError.Unknown(IllegalStateException("Invalid transport response"))))
        }
    } ?: V2Attempt(V2Result.Failure(AppError.Offline))

    private fun request(
        method: HttpMethod,
        path: List<String>,
        query: Map<String, String>,
        requestId: String?,
        body: JsonElement?,
    ): V2Request = V2Request(
        method,
        buildUrl(path, query),
        requestId,
        body,
        isPublicV2Operation(method, path),
        if (config.debug) v2RouteTemplate(path) else null,
    )

    private fun buildUrl(pathSegments: List<String>, query: Map<String, String>): Url {
        require(pathSegments.firstOrNull() == "v2" && pathSegments.size > 1 || pathSegments in rootProbes)
        require(pathSegments.none { it.isBlank() || it == "." || it == ".." })
        return URLBuilder(baseUrl).apply {
            encodedPath = ""
            appendPathSegments(pathSegments, encodeSlash = true)
            query.forEach { (name, value) -> parameters.append(name, value) }
        }.build()
    }

    fun close() = client.close()

    private companion object {
        val retryDelays = listOf(500L, 1_500L)
        val replayableMethods = setOf(HttpMethod.Get, HttpMethod.Put, HttpMethod.Delete)
        val rootProbes = setOf(listOf("healthz"), listOf("readyz"))
    }
}

private class V2Request(
    val method: HttpMethod,
    val target: Url,
    val requestId: String?,
    val body: JsonElement?,
    val isPublic: Boolean,
    val logRoute: String?,
)

private class V2Attempt<T>(
    val result: V2Result<T>,
    val refreshable401: Boolean = false,
)

private fun V2Result<*>.isTransportFailure(): Boolean =
    this is V2Result.Failure && (error == AppError.Offline || error is AppError.Server)

private fun tokenAcquisitionFailure(): V2Result.Failure =
    V2Result.Failure(AppError.Unknown(IllegalStateException("Token acquisition failed")))

private suspend inline fun <reified T : Any> readResource(response: HttpResponse): T {
    require(response.status != HttpStatusCode.NoContent)
    return response.body<T>()
}
