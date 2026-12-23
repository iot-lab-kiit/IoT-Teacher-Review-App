package `in`.iot.lab.network.di

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class DebugLoggingTest {

    @Test
    fun `debug build logs only method, path and status`() {
        assertEquals(listOf("POST /authenticate 200"), logsFor(isDebug = true))
    }

    @Test
    fun `release build logs nothing`() {
        assertEquals(emptyList<String>(), logsFor(isDebug = false))
    }

    private fun logsFor(isDebug: Boolean): List<String> {
        val logs = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addDebugLogging(isDebug) { logs += it }
            // Answers in place of a server, so no request leaves the test.
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("secret response".toResponseBody())
                    .build()
            }
            .build()
        val request = Request.Builder()
            .url("https://example.invalid/authenticate?name=secret-query")
            .header("Authorization", "Bearer secret-token")
            .post("secret body".toRequestBody())
            .build()

        client.newCall(request).execute().close()
        return logs
    }
}
