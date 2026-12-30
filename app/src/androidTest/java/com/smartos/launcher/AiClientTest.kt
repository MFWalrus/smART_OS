package com.smartos.launcher

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartos.launcher.assistant.AiClient
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class AiClientTest {
    @Test fun sendsOllamaMessageToConfiguredLocalEndpoint() {
        ServerSocket(0).use { server ->
            server.soTimeout = 10000
            val worker = Executors.newSingleThreadExecutor()
            try {
                val request = worker.submit<String> {
                    server.accept().use { socket ->
                        socket.soTimeout = 10000
                        val input = socket.getInputStream()
                        val header = StringBuilder()
                        while (!header.endsWith("\r\n\r\n")) {
                            val b = input.read()
                            check(b >= 0 && header.length < 32768)
                            header.append(b.toChar())
                        }
                        val length = Regex("(?im)^content-length:\\s*(\\d+)").find(header)?.groupValues?.get(1)?.toInt() ?: 0
                        val body = ByteArray(length)
                        var offset = 0
                        while (offset < length) { val n = input.read(body, offset, length - offset); check(n > 0); offset += n }
                        val response = """{"message":{"content":"Local response"}}""".toByteArray()
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${response.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(response); flush()
                        }
                        header.toString() + String(body)
                    }
                }
                val response = AiClient.chat("http://127.0.0.1:${server.localPort}", "demo", "hello", "", true)
                assertEquals("Local response", response)
                val captured = request.get(10, TimeUnit.SECONDS)
                assertTrue(captured.startsWith("POST /api/chat "))
                assertTrue(captured.contains("\"content\":\"hello\""))
                assertTrue(captured.contains("\"model\":\"demo\""))
            } finally { worker.shutdownNow() }
        }
    }
    @Test fun rejectsCredentialsAndQueriesInEndpointUrls() {
        listOf("https://user:secret@example.com/v1", "https://example.com/v1?key=secret", "https://example.com/v1#fragment").forEach { url ->
            assertTrue(runCatching { AiClient.validateEndpoint(url, "") }.isFailure)
        }
    }
    @Test fun refusesApiKeysOverPlainHttp() {
        val error = runCatching { AiClient.chat("http://127.0.0.1:1", "demo", "hello", "secret", false) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("API keys require HTTPS", error?.message)
    }
}
