package cz.feicargo.application

import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import cz.feicargo.user.usecase.SyncAuthenticatedUserUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.auth.AuthenticationConfig
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.basic
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.plugins.di.dependencies
import io.ktor.server.response.respond
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

const val AUTH_JWT = "auth-jwt"

// Realm role z Keycloaku (claim roles)
const val ROLE_ADMIN = "admin"
const val ROLE_CUSTOMER = "customer"

data class AuthenticatedUser(
    val id: Uuid,
    val email: String,
    val name: String,
    val roles: Set<String>,
) {
    val isAdmin: Boolean get() = ROLE_ADMIN in roles
    val isCustomer: Boolean get() = ROLE_CUSTOMER in roles
}

fun ApplicationCall.authenticatedUser(): AuthenticatedUser {
    val principal =
        principal<JWTPrincipal>()
            ?: throw IllegalStateException("Missing authenticated JWT principal.")
    val payload = principal.payload

    return AuthenticatedUser(
        id = Uuid.parse(payload.subject),
        email = payload.getClaim("email").asString().orEmpty(),
        name =
            payload.getClaim("name").asString()
                ?: payload.getClaim("preferred_username").asString().orEmpty(),
        roles =
            payload
                .getClaim("roles")
                .asList(String::class.java)
                ?.toSet()
                .orEmpty(),
    )
}

suspend fun ApplicationCall.requireRole(
    role: String,
    forbiddenMessage: String,
): AuthenticatedUser? {
    val user = authenticatedUser()
    if (role in user.roles) return user

    respond(HttpStatusCode.Forbidden, forbiddenMessage)
    return null
}

suspend fun ApplicationCall.requireAdmin(): AuthenticatedUser? = requireRole(ROLE_ADMIN, "Admin access required.")

suspend fun ApplicationCall.requireCustomer(): AuthenticatedUser? =
    requireRole(ROLE_CUSTOMER, "Only customers are allowed to create orders.")

fun Application.authenticationModule() {
    val issuer = environment.config.property("keycloak.issuer").getString()
    val jwksUrl = environment.config.property("keycloak.jwksUrl").getString()
    val audience = environment.config.property("keycloak.audience").getString()
    val swaggerUsername = environment.config.property("swagger.username").getString()
    val swaggerPassword = environment.config.property("swagger.password").getString()

    val jwkProvider =
        JwkProviderBuilder(URI(jwksUrl).toURL())
            .cached(10, 24, TimeUnit.HOURS)
            .rateLimited(10, 1, TimeUnit.MINUTES)
            .build()

    install(Authentication) {
        keycloakConfiguration(jwkProvider, issuer, audience)
        swaggerConfiguration(swaggerUsername, swaggerPassword)
    }
}

private fun AuthenticationConfig.keycloakConfiguration(
    jwkProvider: JwkProvider,
    issuer: String,
    audience: String,
) = jwt(AUTH_JWT) {
    realm = "feicargo"
    verifier(jwkProvider, issuer) {
        acceptLeeway(3)
        withAudience(audience)
    }
    validate { credential ->
        val subject = credential.payload.subject ?: return@validate null
        // Ověříme, že sub je platné UUID
        if (runCatching { Uuid.parse(subject) }.isFailure) return@validate null
        JWTPrincipal(credential.payload)
    }
    challenge { _, _ ->
        call.respond(HttpStatusCode.Unauthorized, "Token is not valid or has expired.")
    }
}

fun AuthenticationConfig.swaggerConfiguration(
    username: String,
    password: String,
) = basic("swagger") {
    realm = "feicargo"
    validate { credentials ->
        val isValid =
            credentials.name == username &&
                credentials.password == password
        if (isValid) {
            UserIdPrincipal(credentials.name)
        } else {
            null
        }
    }
}

/**
 * Po ověření tokenu zajistí, že uživatel existuje v databázi (uživatelé registrovaní
 * v Keycloaku se tak založí při prvním požadavku), a zablokovanému uživateli vrátí 403.
 */
val UserAccessPlugin =
    createRouteScopedPlugin(name = "UserAccessPlugin") {
        on(AuthenticationChecked) { call ->
            if (call.principal<JWTPrincipal>() == null) return@on

            val user = call.authenticatedUser()
            val useCase = call.application.dependencies.resolve<SyncAuthenticatedUserUseCase>()
            val result = useCase(SyncAuthenticatedUserUseCase.Context(user.id, user.email, user.name))

            if (result is SyncAuthenticatedUserUseCase.Result.Blocked) {
                call.respond(HttpStatusCode.Forbidden, "Your account has been blocked.")
            }
        }
    }
