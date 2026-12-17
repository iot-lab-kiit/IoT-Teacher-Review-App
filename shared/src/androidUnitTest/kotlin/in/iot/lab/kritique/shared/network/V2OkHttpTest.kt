package `in`.iot.lab.kritique.shared.network

import com.sun.net.httpserver.HttpServer
import io.ktor.http.HttpMethod
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

class V2OkHttpTest {
    @Test
    fun postWithImmediateRetryAfterIsSentOnlyOnce() = runBlocking {
        val sends = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v2/reviews") { exchange ->
            exchange.use {
                val first = sends.incrementAndGet() == 1
                if (first) exchange.responseHeaders.add("Retry-After", "0")
                exchange.sendResponseHeaders(if (first) 503 else 204, -1)
            }
        }
        server.start()
        val client = createPlatformV2Client(
            mockV2Config.copy(
                baseUrl = "http://127.0.0.1:${server.address.port}/v2",
                allowInsecureLoopback = true,
            ),
            auth = V2Auth(tokenProvider = { _, _ -> TokenLookup.Available(TokenSession(), "test-id-token") }),
        )
        try {
            val result = client.requestNoContent(HttpMethod.Post, listOf("v2", "reviews"))
            assertEquals(V2Result.Failure(AppError.Server(null)), result)
            assertEquals(1, sends.get())
        } finally {
            client.close()
            server.stop(0)
        }
    }
}
