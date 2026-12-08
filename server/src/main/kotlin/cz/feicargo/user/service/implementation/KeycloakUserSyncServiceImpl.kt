package cz.feicargo.user.service.implementation

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.user.persistence.UserRepository
import cz.feicargo.user.service.KeycloakUserService
import cz.feicargo.user.service.KeycloakUserSyncResult
import cz.feicargo.user.service.KeycloakUserSyncService

class KeycloakUserSyncServiceImpl(
    private val userRepository: UserRepository,
    private val keycloakUserService: KeycloakUserService,
    private val transactionManager: TransactionManager,
) : KeycloakUserSyncService {

    override suspend fun syncBlockedStates(): KeycloakUserSyncResult {
        val users = transactionManager.newTransaction { userRepository.selectAll() }
        val enabledInKeycloak = keycloakUserService.getEnabledStates()

        var updatedCount = 0
        var missingCount = 0

        for (user in users) {
            val isEnabled = enabledInKeycloak[user.id.value]
            if (isEnabled == null) {
                missingCount++
                continue
            }

            val shouldBeEnabled = !user.isBlocked
            if (isEnabled == shouldBeEnabled) continue

            keycloakUserService.setUserEnabled(user.id.value, shouldBeEnabled)
            if (user.isBlocked) {
                keycloakUserService.logoutUser(user.id.value)
            }
            updatedCount++
        }

        return KeycloakUserSyncResult(updatedCount = updatedCount, missingInKeycloakCount = missingCount)
    }
}
