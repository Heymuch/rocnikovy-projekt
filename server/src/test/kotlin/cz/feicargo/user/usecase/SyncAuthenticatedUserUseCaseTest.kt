package cz.feicargo.user.usecase

import cz.feicargo.user.entity.User
import cz.feicargo.user.usecase.SyncAuthenticatedUserUseCase.Result
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.SampleUser
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncAuthenticatedUserUseCaseTest {
    private val transactions = FakeTransactionManager()
    private val user = SampleUser.HARRY

    @Test
    fun `create user on first request`() =
        runBlocking<Unit> {
            val users = repository()

            assertEquals(Result.Active, sync(users))
            assertEquals(listOf(user), users.upserted)
        }

    @Test
    fun `use email as name of new user without name`() =
        runBlocking<Unit> {
            val users = repository()

            sync(users, name = "")

            assertEquals(user.email.value, users.current(user).name.value)
        }

    @Test
    fun `do not write user without changes`() =
        runBlocking<Unit> {
            val users = repository(user)

            assertEquals(Result.Active, sync(users))
            assertTrue(users.upserted.isEmpty())
        }

    @Test
    fun `update changed email and name`() =
        runBlocking<Unit> {
            val users = repository(user)

            sync(users, email = "new@example.com")
            assertEquals(user.copy(email = User.Email("new@example.com")), users.current(user))

            sync(users, email = "new@example.com", name = "Harry James Potter")
            assertEquals("Harry James Potter", users.current(user).name.value)
        }

    @Test
    fun `keep stored values when token does not contain them`() =
        runBlocking<Unit> {
            val users = repository(user)

            sync(users, email = "", name = " ")

            assertEquals(user, users.current(user))
            assertTrue(users.upserted.isEmpty())
        }

    @Test
    fun `report blocked user and keep them blocked after update`() =
        runBlocking<Unit> {
            val users = repository(user.copy(isBlocked = true))

            assertEquals(Result.Blocked, sync(users, name = "Harry James Potter"))
            assertTrue(users.current(user).isBlocked)
        }

    private fun repository(vararg users: User) = InMemoryUserRepository(transactions, *users)

    private suspend fun sync(
        users: InMemoryUserRepository,
        email: String = user.email.value,
        name: String = user.name.value,
    ) = SyncAuthenticatedUserUseCase(users, transactions)(
        SyncAuthenticatedUserUseCase.Context(user.id.value, email, name),
    )
}
