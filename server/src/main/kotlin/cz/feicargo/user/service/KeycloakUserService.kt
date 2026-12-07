package cz.feicargo.user.service

import kotlin.uuid.Uuid

interface KeycloakUserService {
    suspend fun setUserBlocked(userId: Uuid, isBlocked: Boolean)
}
