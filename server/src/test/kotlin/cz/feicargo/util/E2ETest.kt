package cz.feicargo.util

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.config.mergeWith
import io.ktor.server.testing.testApplication
import org.testcontainers.postgresql.PostgreSQLContainer

abstract class E2ETest {
    protected fun e2eTest(block: suspend (client: HttpClient) -> Unit) =
        testApplication {
            environment { config = testConfig }

            val client =
                createClient {
                    install(ContentNegotiation) { json() }
                }
            block(client)
        }

    protected fun HttpRequestBuilder.authenticateAs(user: TestUser) = bearerAuth(TestTokenIssuer.issueToken(user))

    private companion object {
        const val MODULES = "ktor.application.modules"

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
                ).apply {
                    // Plánované úlohy by testům měnily data a volaly Keycloak
                    put(MODULES, config.property(MODULES).getList().filterNot { it.endsWith(".schedulingModule") })
                },
            )
        }
    }
}
