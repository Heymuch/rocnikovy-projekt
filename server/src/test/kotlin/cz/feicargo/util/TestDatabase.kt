package cz.feicargo.util

import io.r2dbc.postgresql.PostgresqlConnectionConfiguration
import io.r2dbc.postgresql.PostgresqlConnectionFactory
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabaseConfig
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import org.testcontainers.utility.MountableFile

object TestDatabase {
    private val image =
        DockerImageName
            .parse("docker.io/pgrouting/pgrouting:18-3.6-4.0.1")
            .asCompatibleSubstituteFor("postgres")

    const val FLYWAY_USER = "flyway"
    const val FLYWAY_PASSWORD = "password"

    val container: PostgreSQLContainer by lazy { startContainer() }

    val database: R2dbcDatabase by lazy {
        migrate(container)
        connect(container)
    }

    private fun startContainer() =
        PostgreSQLContainer(image)
            .withEnv("FLYWAY_USER", FLYWAY_USER)
            .withEnv("FLYWAY_PASSWORD", FLYWAY_PASSWORD)
            .withCopyFileToContainer(
                MountableFile.forHostPath("../database/init"),
                "/docker-entrypoint-initdb.d",
            ).also { it.start() }

    private fun migrate(container: PostgreSQLContainer) {
        Flyway
            .configure()
            .dataSource(container.jdbcUrl, FLYWAY_USER, FLYWAY_PASSWORD)
            .locations("classpath:database/migration")
            .load()
            .migrate()
    }

    private fun connect(container: PostgreSQLContainer) =
        R2dbcDatabase.connect(
            connectionFactory =
                PostgresqlConnectionFactory(
                    PostgresqlConnectionConfiguration
                        .builder()
                        .host(container.host)
                        .port(container.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT))
                        .database(container.databaseName)
                        .username(container.username)
                        .password(container.password)
                        .build(),
                ),
            databaseConfig =
                R2dbcDatabaseConfig {
                    explicitDialect = PostgreSQLDialect()
                },
        )
}
