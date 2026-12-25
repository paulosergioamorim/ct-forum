package br.edu.ctforum.integration.email

import br.edu.ctforum.email.client.KeycloakAddressLookup
import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSenderImpl
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.system.measureNanoTime
import kotlin.test.assertTrue

/** Plan feature-slices S2, criterion 11: with the timeouts of the application, against servers that never answer. */
@IntegrationTest
class EmailTimeoutTest {
    @Autowired
    lateinit var configured: JavaMailSenderImpl

    private val loopback = InetAddress.getLoopbackAddress()

    @Test
    fun `criterion 11 - a send fails after 10 seconds of connecting or of reading, in SMTP and in Keycloak`() {
        val silent = ServerSocket(0, 50, loopback)
        val full = ServerSocket(0, 1, loopback)
        val queued = fillQueueOf(full)
        val pool = Executors.newFixedThreadPool(4)
        try {
            val calls =
                mapOf(
                    "SMTP read" to { smtp(silent.localPort) },
                    "SMTP connect" to { smtp(full.localPort) },
                    "Keycloak read" to { keycloak(silent.localPort) },
                    "Keycloak connect" to { keycloak(full.localPort) },
                )
            val times = calls.mapValues { (_, call) -> pool.submit<Duration> { timeToFail(call) } }
            times.forEach { (name, time) ->
                val seconds = time.get(20, TimeUnit.SECONDS).toMillis() / 1000.0
                assertTrue(seconds in 9.0..15.0, "$name failed after $seconds s")
            }
        } finally {
            // Not closed, which would wait for a call that hangs: it ends when the servers close.
            pool.shutdownNow()
            queued.forEach(Socket::close)
            full.close()
            silent.close()
        }
    }

    private fun smtp(port: Int) {
        val sender =
            JavaMailSenderImpl().also {
                it.host = loopback.hostAddress
                it.port = port
                it.javaMailProperties = configured.javaMailProperties
            }
        sender.send(
            SimpleMailMessage().apply {
                from = "no-reply@uni.edu.br"
                setTo("ana@uni.edu.br")
                text = "corpo"
            },
        )
    }

    private fun keycloak(port: Int) {
        KeycloakAddressLookup("http://${loopback.hostAddress}:$port/realms/forum", "forum-api-mailer", "any").addressOf(UUID.randomUUID())
    }

    private fun timeToFail(call: () -> Unit): Duration {
        val nanos = measureNanoTime { assertTrue(runCatching(call).isFailure, "a server that never answers was not a failure") }
        return Duration.ofNanos(nanos)
    }

    /** Connects until the server, which accepts nobody, stops answering: from then on a connection hangs. */
    private fun fillQueueOf(server: ServerSocket): List<Socket> {
        val connected = mutableListOf<Socket>()
        while (true) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(loopback, server.localPort), 500)
                connected += socket
            } catch (_: SocketTimeoutException) {
                socket.close()
                return connected
            }
        }
    }
}
