package cz.feicargo.util

import cz.feicargo.application.ErrorResponseDTO
import cz.feicargo.commons.controller.rest.INCLUDE_HEADER
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.config.mergeWith
import io.ktor.server.testing.testApplication
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.assertEquals

abstract class E2ETest {
    /** Spustí celou aplikaci; změny, které test provede v databázi, se po něm vrátí zpět. */
    protected fun e2eTest(block: suspend (client: HttpClient) -> Unit) {
        FakeKeycloak.reset()
        TestEmailSender.reset()
        try {
            testApplication {
                environment { config = testConfig }

                val client =
                    createClient {
                        install(ContentNegotiation) { json() }
                    }
                block(client)
            }
        } finally {
            TestDatabase.restoreData()
        }
    }

    protected fun HttpRequestBuilder.authenticateAs(user: TestUser) = bearerAuth(TestTokenIssuer.issueToken(user))

    protected inline fun <reified T : Any> HttpRequestBuilder.jsonBody(body: T) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    protected fun HttpRequestBuilder.include(vararg keys: String) = header(INCLUDE_HEADER, keys.joinToString(","))

    protected suspend fun assertBadRequest(
        message: String,
        response: HttpResponse,
    ) {
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(message, response.body<ErrorResponseDTO>().message)
    }

    private companion object {
        const val MODULES = "ktor.application.modules"
        const val TEST_DOUBLES_MODULE = "cz.feicargo.util.TestEmailSenderKt.testDoublesModule"

        val testConfig: ApplicationConfig by lazy {
            val config = ApplicationConfig("application.yaml")
            val container = TestDatabase.container

            config.mergeWith(
                MapApplicationConfig(
                    "postgresql.server" to container.host,
                    "postgresql.port" to container.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT).toString(),
                    "postgresql.database" to container.databaseName,
                    "postgresql.username" to container.username,
                    "postgresql.password" to container.password,
                    "flyway.username" to TestDatabase.FLYWAY_USER,
                    "flyway.password" to TestDatabase.FLYWAY_PASSWORD,
                    "keycloak.issuer" to TestTokenIssuer.ISSUER,
                    "keycloak.jwksUrl" to TestTokenIssuer.jwksUrl,
                    "keycloak.audience" to TestTokenIssuer.AUDIENCE,
                    "keycloak.tokenUrl" to FakeKeycloak.tokenUrl,
                    "keycloak.adminUsersUrl" to FakeKeycloak.adminUsersUrl,
                ).apply {
                    // Plánované úlohy by testům měnily data a volaly Keycloak
                    val modules = config.property(MODULES).getList().filterNot { it.endsWith(".schedulingModule") }
                    put(MODULES, listOf(TEST_DOUBLES_MODULE) + modules)
                },
            )
        }
    }
}
