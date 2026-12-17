package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.ConnectionPool

internal fun createPlatformV2Client(
    config: V2ClientConfig,
    auth: V2Auth = V2Auth(),
    log: (String) -> Unit = {},
): V2Client = createV2Client(OkHttp, config, auth, log) {
    this.config {
        followRedirects(false)
        followSslRedirects(false)
        retryOnConnectionFailure(false)
        // Isolate origins to prevent OkHttp's 421 retry on a coalesced HTTP/2 connection.
        connectionPool(ConnectionPool())
        // OkHttp otherwise resends a 503 with Retry-After: 0 independently of its retry flag.
        addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            if (response.code == SERVICE_UNAVAILABLE) {
                response.newBuilder().removeHeader("Retry-After").build()
            } else {
                response
            }
        }
    }
}

private const val SERVICE_UNAVAILABLE = 503
