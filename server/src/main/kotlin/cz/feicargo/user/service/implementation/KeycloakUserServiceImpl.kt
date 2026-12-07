package cz.feicargo.user.service.implementation

import cz.feicargo.user.service.KeycloakAdminConfig
import cz.feicargo.user.service.KeycloakUserService
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import kotlin.uuid.Uuid

class KeycloakUserServiceImpl(
    private val config: KeycloakAdminConfig,
) : KeycloakUserService {

    private val logger = LoggerFactory.getLogger(KeycloakUserServiceImpl::class.java)

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                },
            )
        }
    }

    @Serializable
    private data class TokenResponse(
        @SerialName("access_token")
        val accessToken: String,
    )

    @Serializable
    private data class KeycloakUserUpdateRequest(
        val enabled: Boolean,
    )

    override suspend fun setUserBlocked(userId: Uuid, isBlocked: Boolean) {
        val accessToken = fetchServiceAccessToken()

        val updateResponse = client.put("${config.adminUsersUrl}/$userId") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(KeycloakUserUpdateRequest(enabled = !isBlocked))
        }

        if (!updateResponse.status.isSuccess()) {
            val errorBody = updateResponse.bodyAsText()
            throw IllegalStateException(
                "Failed to update user $userId in Keycloak (HTTP ${updateResponse.status.value}): $errorBody",
            )
        }

        if (isBlocked) {
            val logoutResponse = client.post("${config.adminUsersUrl}/$userId/logout") {
                bearerAuth(accessToken)
            }
            if (!logoutResponse.status.isSuccess()) {
                logger.warn(
                    "User {} was disabled in Keycloak, but session logout returned HTTP {}",
                    userId,
                    logoutResponse.status.value,
                )
            }
        }
    }

    private suspend fun fetchServiceAccessToken(): String {
        val response = client.submitForm(
            url = config.tokenUrl,
            formParameters = parameters {
                append("grant_type", "client_credentials")
                append("client_id", config.clientId)
                append("client_secret", config.clientSecret)
            },
        )

        if (!response.status.isSuccess()) {
            val errorBody = response.bodyAsText()
            throw IllegalStateException(
                "Failed to obtain Keycloak service token (HTTP ${response.status.value}): $errorBody",
            )
        }

        return response.body<TokenResponse>().accessToken
    }
}
