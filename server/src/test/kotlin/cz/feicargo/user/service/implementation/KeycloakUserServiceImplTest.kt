package cz.feicargo.user.service.implementation

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import cz.feicargo.user.service.KeycloakAdminConfig
import cz.feicargo.user.service.KeycloakException
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class KeycloakUserServiceImplTest {
    private val keycloak = StubKeycloak()
    private val service =
        KeycloakUserServiceImpl(
            KeycloakAdminConfig(
                tokenUrl = "${keycloak.url}/token",
                adminUsersUrl = "${keycloak.url}/users",
                clientId = "feicargo-server",
                clientSecret = "secret",
            ),
        )

    private val userId = Uuid.random()

    @AfterTest
    fun close() {
        service.close()
        keycloak.close()
    }

    @Test
    fun `authenticate by client credentials`() =
        runBlocking<Unit> {
            service.setUserEnabled(userId, true)

            assertEquals(
                setOf("grant_type=client_credentials", "client_id=feicargo-server", "client_secret=secret"),
                keycloak.tokenRequests
                    .single()
                    .split("&")
                    .toSet(),
            )
        }

    @Test
    fun `set whether user is enabled`() =
        runBlocking<Unit> {
            assertTrue(service.setUserEnabled(userId, false))
            assertTrue(service.setUserEnabled(userId, true))

            assertEquals(
                listOf("PUT /users/$userId {\"enabled\":false}", "PUT /users/$userId {\"enabled\":true}"),
                keycloak.adminRequests,
            )
        }

    @Test
    fun `report user missing in Keycloak`() =
        runBlocking<Unit> {
            keycloak.respond = { Response(404) }

            assertFalse(service.setUserEnabled(userId, true))
        }

    @Test
    fun `fail when Keycloak returns error`() =
        runBlocking<Unit> {
            keycloak.respond = { Response(500, "database is down") }

            val error = assertFailsWith<KeycloakException> { service.setUserEnabled(userId, true) }
            assertContains(error.message.orEmpty(), "HTTP 500")
            assertContains(error.message.orEmpty(), "database is down")
            assertFailsWith<KeycloakException> { service.getEnabledStates() }
        }

    @Test
    fun `fail when Keycloak is unreachable`() =
        runBlocking<Unit> {
            keycloak.close()

            assertFailsWith<KeycloakException> { service.setUserEnabled(userId, true) }
            assertFailsWith<KeycloakException> { service.getEnabledStates() }
        }

    @Test
    fun `fail when response is malformed`() =
        runBlocking<Unit> {
            keycloak.respond = { Response(200, "{}") }

            assertFailsWith<KeycloakException> { service.getEnabledStates() }
        }

    @Test
    fun `log out user`() =
        runBlocking<Unit> {
            service.logoutUser(userId)

            assertEquals(listOf("POST /users/$userId/logout"), keycloak.adminRequests)
        }

    @Test
    fun `ignore failed logout`() =
        runBlocking<Unit> {
            keycloak.respond = { Response(500) }
            service.logoutUser(userId)

            keycloak.close()
            service.logoutUser(userId)
        }

    @Test
    fun `load states of all users page by page`() =
        runBlocking<Unit> {
            val states = List(250) { Uuid.random() to (it % 3 != 0) }.toMap()
            keycloak.respond = { exchange ->
                val query =
                    exchange.requestURI.query
                        .split("&")
                        .associate { it.substringBefore("=") to it.substringAfter("=") }
                val page =
                    states.entries
                        .drop(query.getValue("first").toInt())
                        .take(query.getValue("max").toInt())
                Response(200, page.joinToString(",", "[", "]") { (id, enabled) -> """{"id":"$id","enabled":$enabled}""" })
            }

            assertEquals(states, service.getEnabledStates())
            assertEquals(3, keycloak.adminRequests.size)
        }

    @Test
    fun `stop loading users after full last page`() =
        runBlocking<Unit> {
            val page = List(100) { """{"id":"${Uuid.random()}"}""" }.joinToString(",", "[", "]")
            keycloak.respond = { exchange -> Response(200, if ("first=0" in exchange.requestURI.query) page else "[]") }

            assertEquals(100, service.getEnabledStates().size)
            assertEquals(2, keycloak.adminRequests.size)
        }

    @Test
    fun `skip accounts whose ID is not UUID`() =
        runBlocking<Unit> {
            keycloak.respond = {
                Response(200, """[{"id":"service-account","enabled":true},{"id":"$userId","enabled":false,"username":"harry"}]""")
            }

            assertEquals(mapOf(userId to false), service.getEnabledStates())
        }

    @Test
    fun `reuse valid token`() =
        runBlocking<Unit> {
            repeat(3) { service.setUserEnabled(userId, true) }

            assertEquals(1, keycloak.tokenRequests.size)
        }

    @Test
    fun `do not reuse token which is about to expire`() =
        runBlocking<Unit> {
            keycloak.tokenValiditySeconds = 30

            repeat(2) { service.setUserEnabled(userId, true) }

            assertEquals(2, keycloak.tokenRequests.size)
        }

    /** Po restartu Keycloak dříve vydané tokeny neuznává. */
    @Test
    fun `get new token and repeat request when token is rejected`() =
        runBlocking<Unit> {
            service.setUserEnabled(userId, true)
            keycloak.revokeTokens()

            assertTrue(service.setUserEnabled(userId, false))
            assertEquals(2, keycloak.tokenRequests.size)
            assertEquals("PUT /users/$userId {\"enabled\":false}", keycloak.adminRequests.last())
        }

    @Test
    fun `repeat rejected request only once`() =
        runBlocking<Unit> {
            keycloak.respond = { Response(401) }

            assertFailsWith<KeycloakException> { service.setUserEnabled(userId, true) }
            assertEquals(2, keycloak.adminRequests.size)
        }

    private data class Response(
        val status: Int,
        val body: String = "",
    )

    /** HTTP server s nastavitelnými odpověďmi, který zaznamenává požadavky. */
    private class StubKeycloak : AutoCloseable {
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)

        val url = "http://${server.address.hostString}:${server.address.port}"
        val tokenRequests = CopyOnWriteArrayList<String>()

        /** Přijaté požadavky s platným tokenem. */
        val adminRequests = CopyOnWriteArrayList<String>()

        @Volatile
        var tokenValiditySeconds = 300

        @Volatile
        var respond: (HttpExchange) -> Response = { Response(204) }

        @Volatile
        private var validToken: String? = null

        init {
            server.createContext("/") { exchange ->
                exchange.use {
                    val response = handle(it)
                    val body = response.body.encodeToByteArray()
                    it.responseHeaders.add("Content-Type", "application/json")
                    // Délka -1 znamená odpověď bez těla
                    it.sendResponseHeaders(response.status, if (body.isEmpty()) -1 else body.size.toLong())
                    if (body.isNotEmpty()) it.responseBody.write(body)
                }
            }
            server.start()
        }

        fun revokeTokens() {
            validToken = null
        }

        override fun close() = server.stop(0)

        private fun handle(exchange: HttpExchange): Response {
            val body = exchange.requestBody.readBytes().decodeToString()
            val path = exchange.requestURI.path

            if (path == "/token") {
                tokenRequests += body
                validToken = "token-${tokenRequests.size}"
                return Response(200, """{"access_token":"$validToken","expires_in":$tokenValiditySeconds}""")
            }
            if (exchange.requestHeaders.getFirst("Authorization") != "Bearer $validToken") return Response(401)

            adminRequests += "${exchange.requestMethod} $path $body".trim()
            return respond(exchange)
        }
    }
}
