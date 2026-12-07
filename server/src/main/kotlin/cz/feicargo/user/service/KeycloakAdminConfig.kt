package cz.feicargo.user.service

data class KeycloakAdminConfig(
    val tokenUrl: String,
    val adminUsersUrl: String,
    val clientId: String,
    val clientSecret: String,
)
