package cz.feicargo.user.service

data class KeycloakUserSyncResult(
    val updatedCount: Int,
    val missingInKeycloakCount: Int,
)

/**
 * Srovná stav účtů v Keycloaku (`enabled`) se stavem blokace v databázi.
 * Databáze je zdrojem pravdy – Keycloak se po novém importu realmu (nebo po chybě
 * při blokaci) vrátí do stavu odpovídajícího sloupci `users.is_blocked`.
 */
interface KeycloakUserSyncService {
    suspend fun syncBlockedStates(): KeycloakUserSyncResult
}
