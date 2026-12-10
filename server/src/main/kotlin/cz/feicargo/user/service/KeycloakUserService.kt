package cz.feicargo.user.service

import kotlin.uuid.Uuid

/** Chyba komunikace s Admin API Keycloaku (nedostupnost, timeout, neočekávaná odpověď). */
class KeycloakException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

interface KeycloakUserService {
    /**
     * Povolí nebo zakáže uživateli přihlášení do Keycloaku.
     * Vrací `false`, pokud uživatel v Keycloaku neexistuje.
     *
     * @throws KeycloakException při chybě komunikace s Keycloakem
     */
    suspend fun setUserEnabled(
        userId: Uuid,
        enabled: Boolean,
    ): Boolean

    /** Ukončí všechny aktivní relace uživatele. Chyba se jen zaloguje. */
    suspend fun logoutUser(userId: Uuid)

    /**
     * Vrátí stav `enabled` všech uživatelů realmu podle jejich ID.
     *
     * @throws KeycloakException při chybě komunikace s Keycloakem
     */
    suspend fun getEnabledStates(): Map<Uuid, Boolean>
}
