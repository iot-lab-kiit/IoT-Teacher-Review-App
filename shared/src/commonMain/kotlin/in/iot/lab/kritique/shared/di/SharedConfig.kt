package `in`.iot.lab.kritique.shared.di

/**
 * Build-time values the native app supplies to the shared graph.
 *
 * [baseUrl] is the v2 endpoint (`https://…/v2`). It is a plain value, so the graph needs no
 * Firebase, Google or Microsoft credentials to resolve.
 */
class SharedConfig(
    val baseUrl: String,
    val appVersion: String,
    val platform: String,
    val language: String,
    val debug: Boolean = false,
    val allowInsecureLoopback: Boolean = false,
)
