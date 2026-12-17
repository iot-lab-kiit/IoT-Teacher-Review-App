package `in`.iot.lab.kritique.shared.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement

internal data class V2ClientConfig(
    val baseUrl: String,
    val appVersion: String,
    val platform: String,
    val language: String,
    val attemptTimeoutMillis: Long = 10_000,
    val requestTimeoutMillis: Long = 30_000,
    val allowInsecureLoopback: Boolean = false,
)

internal sealed interface V2Result<out T> {
    data class Success<T>(val value: T) : V2Result<T>
    data class Failure(val error: AppError) : V2Result<Nothing>
}

internal fun <T : HttpClientEngineConfig> createV2Client(
    engineFactory: HttpClientEngineFactory<T>,
    config: V2ClientConfig,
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
    return V2Client(client, baseUrl, config)
}

internal class V2Client(
    private val client: HttpClient,
    private val baseUrl: Url,
    private val config: V2ClientConfig,
) {
    suspend inline fun <reified T : Any> requestResource(
        method: HttpMethod,
        pathSegments: List<String>,
        query: Map<String, String> = emptyMap(),
        requestId: String? = null,
        body: JsonElement? = null,
    ): V2Result<T> = execute(method, buildUrl(pathSegments, query), requestId, body) { response ->
        require(response.status != HttpStatusCode.NoContent)
        response.body<T>()
    }

    suspend fun requestNoContent(
        method: HttpMethod,
        pathSegments: List<String>,
        query: Map<String, String> = emptyMap(),
        requestId: String? = null,
        body: JsonElement? = null,
    ): V2Result<Unit> = execute(method, buildUrl(pathSegments, query), requestId, body) { }

    private suspend fun <T> execute(
        method: HttpMethod,
        target: Url,
        requestId: String?,
        body: JsonElement?,
        readSuccess: suspend (HttpResponse) -> T,
    ): V2Result<T> {
        return withTimeoutOrNull(config.requestTimeoutMillis) {
            withTimeoutOrNull(config.attemptTimeoutMillis) {
                try {
                    val response = client.request(target) {
                        this.method = method
                        header(HttpHeaders.Accept, ContentType.Application.Json)
                        header("X-App-Version", config.appVersion)
                        header("X-Platform", config.platform)
                        header(HttpHeaders.AcceptLanguage, config.language)
                        requestId?.let { header("X-Request-Id", it) }
                        body?.let {
                            contentType(ContentType.Application.Json)
                            setBody(it)
                        }
                    }
                    if (response.status.isSuccess()) {
                        V2Result.Success(readSuccess(response))
                    } else {
                        V2Result.Failure(
                            mapHttpError(
                                response.status.value,
                                response.bodyAsText(),
                                response.headers["X-Request-Id"],
                                response.headers[HttpHeaders.RetryAfter],
                            ),
                        )
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: IOException) {
                    V2Result.Failure(AppError.Offline)
                } catch (_: Exception) {
                    V2Result.Failure(AppError.Unknown(IllegalStateException("Invalid transport response")))
                }
            }
        } ?: V2Result.Failure(AppError.Offline)
    }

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
        val rootProbes = setOf(listOf("healthz"), listOf("readyz"))
    }
}
