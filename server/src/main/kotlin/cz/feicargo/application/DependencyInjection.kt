package cz.feicargo.application

import cz.feicargo.application.di.controllers
import cz.feicargo.application.di.repositories
import cz.feicargo.application.di.services
import cz.feicargo.application.di.useCases
import cz.feicargo.notification.service.MailConfig
import cz.feicargo.user.service.KeycloakAdminConfig
import io.ktor.server.application.Application
import io.ktor.server.plugins.di.dependencies

fun Application.dependencyInjectionModule() {
    val config = environment.config

    dependencies {
        repositories()
        services()
        useCases()
        controllers()

        provide<KeycloakAdminConfig> {
            KeycloakAdminConfig(
                tokenUrl = config.property("keycloak.tokenUrl").getString(),
                adminUsersUrl = config.property("keycloak.adminUsersUrl").getString(),
                clientId = config.property("keycloak.clientId").getString(),
                clientSecret = config.property("keycloak.clientSecret").getString(),
            )
        }

        provide<MailConfig> {
            MailConfig(
                host = config.property("mail.host").getString(),
                port = config.property("mail.port").getString().toInt(),
                from = config.property("mail.from").getString(),
                fromName = config.property("mail.fromName").getString(),
                username = config.property("mail.username").getString(),
                password = config.property("mail.password").getString(),
                startTls = config.property("mail.startTls").getString().toBoolean(),
                timeoutMillis = config.propertyOrNull("mail.timeoutMillis")?.getString()?.toLong() ?: 10_000,
            )
        }
    }
}
