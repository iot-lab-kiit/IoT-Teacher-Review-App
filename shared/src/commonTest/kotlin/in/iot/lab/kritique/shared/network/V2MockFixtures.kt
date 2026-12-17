package `in`.iot.lab.kritique.shared.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

internal val mockV2Config = V2ClientConfig(
    baseUrl = "https://kritique.example/v2/",
    appVersion = "3.0.0",
    platform = "android",
    language = "en-IN",
)

internal suspend fun <T> TestScope.withMockV2Client(
    config: V2ClientConfig = mockV2Config,
    auth: V2Auth = V2Auth(mockTokenProvider()),
    log: (String) -> Unit = {},
    handler: MockRequestHandler,
    block: suspend (V2Client) -> T,
): T {
    val client = createV2Client(MockEngine, config, auth, log) {
        dispatcher = StandardTestDispatcher(testScheduler)
        addHandler(handler)
    }
    return try {
        block(client)
    } finally {
        client.close()
    }
}

private fun mockTokenProvider(): TokenProvider {
    val session = TokenSession()
    return TokenProvider { _, _ -> TokenLookup.Available(session, "fixture-token") }
}

// Examples from Kritique-Backend openapi/v2.yaml: listUniversities, getMe, and components.responses.
internal const val OPENAPI_REQUEST_ID = "00000000-0000-4000-8000-000000000026"

internal val universityExample = """
    {
      "items": [{
        "slug": "demo",
        "name": "Demo University",
        "shortName": "Demo",
        "logoUrl": null,
        "domains": ["university.example"],
        "providers": ["google"],
        "status": "active"
      }],
      "nextCursor": null
    }
""".trimIndent()

internal val accountExample = """
    {
      "id": "demo-account",
      "name": "Demo Student",
      "anonName": "Quiet Finch",
      "email": "student@university.example",
      "photoUrl": null,
      "universitySlug": "demo",
      "termsVersion": "demo-terms-1",
      "termsAcceptedAt": "2026-01-15T10:20:30Z",
      "termsAcceptanceRequired": false
    }
""".trimIndent()

internal fun openApiErrorExample(code: String, message: String, fields: String? = null): String = """
    {"error":{"code":"$code","message":"$message","requestId":"$OPENAPI_REQUEST_ID"${fields.orEmpty()}}}
""".trimIndent()
