package cz.feicargo.user.usecase

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import cz.feicargo.user.service.KeycloakException
import cz.feicargo.user.service.KeycloakUserService
import org.slf4j.LoggerFactory
import kotlin.uuid.Uuid

class BlockUserUseCase(
    private val userRepository: UserRepository,
    private val keycloakUserService: KeycloakUserService,
    private val transactionManager: TransactionManager,
) : UseCase<BlockUserUseCase.Context, BlockUserUseCase.Result> {
    private val logger = LoggerFactory.getLogger(BlockUserUseCase::class.java)

    data class Context(
        val targetUserId: Uuid,
        val currentUserId: Uuid,
        val isBlocked: Boolean,
    ) : UseCase.Context

    sealed interface Result : UseCase.Result {
        data class Success(
            val user: User,
        ) : Result

        data object NotFound : Result

        data object SelfBlockNotAllowed : Result

        data object IdentityProviderUnavailable : Result
    }

    override suspend fun invoke(context: Context): Result {
        if (context.targetUserId == context.currentUserId) {
            return Result.SelfBlockNotAllowed
        }

        val userId = User.Id(context.targetUserId)
        val original =
            transactionManager.newTransaction {
                userRepository.select(listOf(userId)).firstOrNull()
            } ?: return Result.NotFound

        val updatedUser =
            transactionManager.newTransaction {
                userRepository.updateBlocked(userId, context.isBlocked)
            } ?: return Result.NotFound

        try {
            val existsInKeycloak = keycloakUserService.setUserEnabled(context.targetUserId, !context.isBlocked)
            if (!existsInKeycloak) {
                logger.warn("User {} does not exist in Keycloak, block state stored only in database", userId.value)
            } else if (context.isBlocked) {
                keycloakUserService.logoutUser(context.targetUserId)
            }
        } catch (e: KeycloakException) {
            logger.error("Failed to propagate block state of user {} to Keycloak, reverting", userId.value, e)
            transactionManager.newTransaction {
                userRepository.updateBlocked(userId, original.isBlocked)
            }
            return Result.IdentityProviderUnavailable
        }

        return Result.Success(updatedUser)
    }
}
