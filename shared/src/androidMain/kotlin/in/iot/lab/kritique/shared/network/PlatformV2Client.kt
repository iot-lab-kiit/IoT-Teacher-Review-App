package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.okhttp.OkHttp

internal fun createPlatformV2Client(config: V2ClientConfig): V2Client = createV2Client(OkHttp, config) {
    this.config {
        followRedirects(false)
        followSslRedirects(false)
        retryOnConnectionFailure(false)
    }
}
