package cz.feicargo.user.usecase

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import kotlin.uuid.Uuid

/**
 * Zajistí, že přihlášený uživatel z Keycloaku existuje v tabulce `users`
 * (při prvním požadavku ho založí, při změně e-mailu nebo jména je aktualizuje),
 * a vrátí, zda je uživatel zablokovaný.
 */
class SyncAuthenticatedUserUseCase(
    private val userRepository: UserRepository,
    private val transactionManager: TransactionManager,
) : UseCase<SyncAuthenticatedUserUseCase.Context, SyncAuthenticatedUserUseCase.Result> {
    data class Context(
        val userId: Uuid,
        val email: String,
        val name: String,
    ) : UseCase.Context

    sealed interface Result : UseCase.Result {
        data object Active : Result

        data object Blocked : Result
    }

    override suspend fun invoke(context: Context): Result =
        transactionManager.newTransaction {
            val existing = userRepository.select(listOf(User.Id(context.userId))).firstOrNull()

            // Chybějící claim v tokenu nesmí přepsat již uloženou hodnotu
            val email = context.email.ifBlank { existing?.email?.value.orEmpty() }
            val name = context.name.ifBlank { existing?.name?.value ?: email }

            val isUpToDate =
                existing != null &&
                    existing.email.value == email &&
                    existing.name.value == name

            if (!isUpToDate) {
                userRepository.upsert(
                    User(
                        id = User.Id(context.userId),
                        email = User.Email(email),
                        name = User.Name(name),
                        isBlocked = existing?.isBlocked ?: false,
                    ),
                )
            }

            if (existing?.isBlocked == true) Result.Blocked else Result.Active
        }
}
