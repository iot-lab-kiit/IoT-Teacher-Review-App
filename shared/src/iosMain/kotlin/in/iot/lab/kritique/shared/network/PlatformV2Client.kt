package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.darwin.Darwin

internal fun createPlatformV2Client(config: V2ClientConfig): V2Client = createV2Client(Darwin, config)
