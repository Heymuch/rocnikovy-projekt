package cz.feicargo.util

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

/** Náhrada té části Keycloaku, kterou server volá: vydání servisního tokenu a správa uživatelů. */
object FakeKeycloak {
    private const val SERVICE_TOKEN = "service-token"

    private val enabledByUserId = ConcurrentHashMap<String, Boolean>()
    private val loggedOutUserIds = ConcurrentHashMap.newKeySet<String>()

    /** Při `false` odpovídá na všechny požadavky chybou 503. */
    @Volatile
    var isAvailable = true

    private val server by lazy {
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            createContext("/") { exchange -> exchange.use(::handle) }
            start()
        }
    }

    private val baseUrl get() = "http://${server.address.hostString}:${server.address.port}"
    val tokenUrl get() = "$baseUrl/token"
    val adminUsersUrl get() = "$baseUrl/users"

    fun isEnabled(user: TestUser): Boolean? = enabledByUserId[user.id]

    fun isLoggedOut(user: TestUser): Boolean = user.id in loggedOutUserIds

    fun removeUser(user: TestUser) {
        enabledByUserId.remove(user.id)
    }

    fun reset() {
        isAvailable = true
        loggedOutUserIds.clear()
        enabledByUserId.clear()
        TestUser.entries.forEach { enabledByUserId[it.id] = true }
    }

    private fun handle(exchange: HttpExchange) {
        val body = exchange.requestBody.readBytes().decodeToString()
        val path =
            exchange.requestURI.path
                .trim('/')
                .split('/')

        when {
            !isAvailable -> exchange.respond(503)
            path == listOf("token") ->
                exchange.respond(200, """{"access_token": "$SERVICE_TOKEN", "expires_in": 300}""")
            exchange.requestHeaders.getFirst("Authorization") != "Bearer $SERVICE_TOKEN" -> exchange.respond(401)
            path.first() != "users" || !enabledByUserId.containsKey(path.getOrNull(1).orEmpty()) -> exchange.respond(404)
            exchange.requestMethod == "PUT" && path.size == 2 -> {
                val enabled = Json.parseToJsonElement(body).jsonObject.getValue("enabled")
                enabledByUserId[path[1]] = enabled.jsonPrimitive.boolean
                exchange.respond(204)
            }
            exchange.requestMethod == "POST" && path.drop(2) == listOf("logout") -> {
                loggedOutUserIds += path[1]
                exchange.respond(204)
            }
            else -> exchange.respond(404)
        }
    }

    private fun HttpExchange.respond(
        status: Int,
        json: String = "",
    ) {
        responseHeaders.add("Content-Type", "application/json")
        // Délka -1 znamená odpověď bez těla
        sendResponseHeaders(status, if (json.isEmpty()) -1 else json.length.toLong())
        if (json.isNotEmpty()) responseBody.write(json.encodeToByteArray())
    }
}
