package cz.feicargo.user.service.implementation

import cz.feicargo.user.service.KeycloakAdminConfig
import cz.feicargo.user.service.KeycloakException
import cz.feicargo.user.service.KeycloakUserService
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.time.Instant
import kotlin.uuid.Uuid

class KeycloakUserServiceImpl(
    private val config: KeycloakAdminConfig,
) : KeycloakUserService,
    AutoCloseable {
    private companion object {
        const val REQUEST_TIMEOUT_MILLIS = 10_000L
        const val CONNECT_TIMEOUT_MILLIS = 5_000L
        const val USERS_PAGE_SIZE = 100

        // Token obnovíme s rezervou, aby nevypršel během požadavku
        const val TOKEN_EXPIRY_MARGIN_SECONDS = 30L
    }

    private val logger = LoggerFactory.getLogger(KeycloakUserServiceImpl::class.java)

    private val client =
        HttpClient(CIO) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            install(HttpTimeout) {
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
            }
        }

    private val tokenMutex = Mutex()
    private var cachedToken: CachedToken? = null

    private data class CachedToken(
        val value: String,
        val expiresAt: Instant,
    )

    @Serializable
    private data class TokenResponse(
        @SerialName("access_token")
        val accessToken: String,
        @SerialName("expires_in")
        val expiresIn: Long,
    )

    @Serializable
    private data class KeycloakUserUpdateRequest(
        val enabled: Boolean,
    )

    @Serializable
    private data class KeycloakUserBrief(
        val id: String,
        val enabled: Boolean = true,
    )

    override suspend fun setUserEnabled(
        userId: Uuid,
        enabled: Boolean,
    ): Boolean {
        val response =
            adminRequest { token ->
                client.put("${config.adminUsersUrl}/$userId") {
                    bearerAuth(token)
                    contentType(ContentType.Application.Json)
                    setBody(KeycloakUserUpdateRequest(enabled = enabled))
                }
            }

        if (response.status == HttpStatusCode.NotFound) return false
        response.ensureSuccess("update user $userId")
        return true
    }

    override suspend fun logoutUser(userId: Uuid) {
        try {
            val response =
                adminRequest { token ->
                    client.post("${config.adminUsersUrl}/$userId/logout") { bearerAuth(token) }
                }
            if (!response.status.isSuccess()) {
                logger.warn("Keycloak logout of user {} returned HTTP {}", userId, response.status.value)
            }
        } catch (e: KeycloakException) {
            logger.warn("Keycloak logout of user {} failed", userId, e)
        }
    }

    override suspend fun getEnabledStates(): Map<Uuid, Boolean> {
        val states = mutableMapOf<Uuid, Boolean>()
        var first = 0

        while (true) {
            val response =
                adminRequest { token ->
                    client.get(config.adminUsersUrl) {
                        bearerAuth(token)
                        parameter("briefRepresentation", true)
                        parameter("first", first)
                        parameter("max", USERS_PAGE_SIZE)
                    }
                }
            response.ensureSuccess("list users")

            val page = wrap("read users list") { response.body<List<KeycloakUserBrief>>() }
            page.forEach { user ->
                // Účty mimo náš formát ID (např. servisní) přeskočíme
                runCatching { Uuid.parse(user.id) }.getOrNull()?.let { states[it] = user.enabled }
            }

            if (page.size < USERS_PAGE_SIZE) return states
            first += USERS_PAGE_SIZE
        }
    }

    override fun close() {
        client.close()
    }

    /**
     * Provede požadavek na Admin API se servisním tokenem. Pokud Keycloak token odmítne
     * (např. po restartu kontejneru), získá nový token a požadavek jednou zopakuje.
     */
    private suspend fun adminRequest(request: suspend (token: String) -> HttpResponse): HttpResponse {
        val response = wrap("call admin API") { request(serviceAccessToken()) }
        if (response.status != HttpStatusCode.Unauthorized) return response

        invalidateToken()
        return wrap("call admin API") { request(serviceAccessToken()) }
    }

    private suspend fun serviceAccessToken(): String =
        tokenMutex.withLock {
            cachedToken
                ?.takeIf { Instant.now().isBefore(it.expiresAt) }
                ?.value
                ?: fetchServiceAccessToken().also { cachedToken = it }.value
        }

    private suspend fun invalidateToken() {
        tokenMutex.withLock { cachedToken = null }
    }

    private suspend fun fetchServiceAccessToken(): CachedToken {
        val response =
            wrap("obtain service token") {
                client.submitForm(
                    url = config.tokenUrl,
                    formParameters =
                        parameters {
                            append("grant_type", "client_credentials")
                            append("client_id", config.clientId)
                            append("client_secret", config.clientSecret)
                        },
                )
            }
        response.ensureSuccess("obtain service token")

        val token = wrap("read service token") { response.body<TokenResponse>() }
        val validSeconds = (token.expiresIn - TOKEN_EXPIRY_MARGIN_SECONDS).coerceAtLeast(0)
        return CachedToken(token.accessToken, Instant.now().plusSeconds(validSeconds))
    }

    private suspend fun HttpResponse.ensureSuccess(action: String) {
        if (status.isSuccess()) return
        val errorBody = runCatching { bodyAsText() }.getOrDefault("")
        throw KeycloakException("Keycloak failed to $action (HTTP ${status.value}): $errorBody")
    }

    // Síťové chyby a timeouty převádíme na KeycloakException, zrušení korutiny propouštíme dál
    private suspend fun <T> wrap(
        action: String,
        block: suspend () -> T,
    ): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: KeycloakException) {
            throw e
        } catch (e: Exception) {
            throw KeycloakException("Keycloak failed to $action: ${e.message}", e)
        }
}
