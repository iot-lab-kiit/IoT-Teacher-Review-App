package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.darwin.Darwin

internal fun createPlatformV2Client(
    config: V2ClientConfig,
    auth: V2Auth = V2Auth(),
    log: (String) -> Unit = {},
): V2Client = createV2Client(Darwin, config, auth, log)
