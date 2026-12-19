package cz.feicargo.user.usecase

import cz.feicargo.user.entity.User
import cz.feicargo.user.usecase.BlockUserUseCase.Result
import cz.feicargo.util.FakeKeycloakUserService
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.SampleUser
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class BlockUserUseCaseTest {
    private val transactions = FakeTransactionManager()
    private val active = SampleUser.HARRY
    private val blocked = SampleUser.RON.copy(isBlocked = true)
    private val users = InMemoryUserRepository(transactions, active, blocked)
    private val keycloak = FakeKeycloakUserService(transactions, active to true, blocked to false)
    private val adminId = Uuid.random()

    @Test
    fun `block user and end their sessions`() =
        runBlocking<Unit> {
            assertEquals(Result.Success(active.copy(isBlocked = true)), setBlocked(active, true))
            assertTrue(users.current(active).isBlocked)
            assertEquals(false, keycloak.isEnabled(active))
            assertEquals(listOf(active.id.value), keycloak.loggedOutIds)
        }

    @Test
    fun `unblock user without logout`() =
        runBlocking<Unit> {
            assertEquals(Result.Success(blocked.copy(isBlocked = false)), setBlocked(blocked, false))
            assertEquals(false, users.current(blocked).isBlocked)
            assertEquals(true, keycloak.isEnabled(blocked))
            assertTrue(keycloak.loggedOutIds.isEmpty())
        }

    @Test
    fun `store block state of user missing in Keycloak`() =
        runBlocking<Unit> {
            val emptyKeycloak = FakeKeycloakUserService(transactions)

            assertEquals(Result.Success(active.copy(isBlocked = true)), setBlocked(active, true, emptyKeycloak))
            assertTrue(users.current(active).isBlocked)
            assertTrue(emptyKeycloak.loggedOutIds.isEmpty())
        }

    @Test
    fun `restore original state when Keycloak is unavailable`() =
        runBlocking<Unit> {
            keycloak.isAvailable = false

            assertEquals(Result.IdentityProviderUnavailable, setBlocked(active, true))
            assertEquals(active, users.current(active))

            // Opakovaná blokace už zablokovaného uživatele ho nesmí odblokovat
            assertEquals(Result.IdentityProviderUnavailable, setBlocked(blocked, true))
            assertEquals(blocked, users.current(blocked))
        }

    @Test
    fun `reject blocking of own account`() =
        runBlocking<Unit> {
            assertEquals(Result.SelfBlockNotAllowed, setBlocked(active, true, currentUserId = active.id.value))
            assertEquals(active, users.current(active))
            assertTrue(keycloak.updatedIds.isEmpty())
        }

    @Test
    fun `return not found for unknown user`() =
        runBlocking<Unit> {
            val unknown = active.copy(id = User.Id(Uuid.random()))

            assertEquals(Result.NotFound, setBlocked(unknown, true))
            assertTrue(keycloak.updatedIds.isEmpty())
        }

    private suspend fun setBlocked(
        user: User,
        isBlocked: Boolean,
        keycloak: FakeKeycloakUserService = this.keycloak,
        currentUserId: Uuid = adminId,
    ) = BlockUserUseCase(users, keycloak, transactions)(
        BlockUserUseCase.Context(user.id.value, currentUserId, isBlocked),
    )
}
