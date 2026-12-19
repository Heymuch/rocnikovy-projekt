package cz.feicargo.user.service.implementation

import cz.feicargo.user.entity.User
import cz.feicargo.user.service.KeycloakException
import cz.feicargo.user.service.KeycloakUserSyncResult
import cz.feicargo.util.FakeKeycloakUserService
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.SampleUser
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class KeycloakUserSyncServiceImplTest {
    private val transactions = FakeTransactionManager()
    private val active = SampleUser.HARRY
    private val blocked = SampleUser.RON.copy(isBlocked = true)

    @Test
    fun `disable and log out blocked user`() =
        runBlocking<Unit> {
            val keycloak = FakeKeycloakUserService(transactions, active to true, blocked to true)

            assertEquals(KeycloakUserSyncResult(1, 0), sync(keycloak, active, blocked))
            assertEquals(false, keycloak.isEnabled(blocked))
            assertEquals(listOf(blocked.id.value), keycloak.updatedIds)
            assertEquals(listOf(blocked.id.value), keycloak.loggedOutIds)
        }

    @Test
    fun `enable active user without logout`() =
        runBlocking<Unit> {
            val keycloak = FakeKeycloakUserService(transactions, active to false)

            assertEquals(KeycloakUserSyncResult(1, 0), sync(keycloak, active))
            assertEquals(true, keycloak.isEnabled(active))
            assertTrue(keycloak.loggedOutIds.isEmpty())
        }

    @Test
    fun `do not update users with matching state`() =
        runBlocking<Unit> {
            val keycloak = FakeKeycloakUserService(transactions, active to true, blocked to false)

            assertEquals(KeycloakUserSyncResult(0, 0), sync(keycloak, active, blocked))
            assertTrue(keycloak.updatedIds.isEmpty())
            assertTrue(keycloak.loggedOutIds.isEmpty())
        }

    @Test
    fun `count users missing in Keycloak and sync the others`() =
        runBlocking<Unit> {
            val keycloak = FakeKeycloakUserService(transactions, blocked to true)

            assertEquals(KeycloakUserSyncResult(1, 1), sync(keycloak, active, blocked))
            assertEquals(listOf(blocked.id.value), keycloak.updatedIds)
        }

    @Test
    fun `fail when Keycloak is unavailable`() =
        runBlocking<Unit> {
            val keycloak = FakeKeycloakUserService(transactions).apply { isAvailable = false }

            assertFailsWith<KeycloakException> { sync(keycloak, active) }
        }

    private suspend fun sync(
        keycloak: FakeKeycloakUserService,
        vararg users: User,
    ) = KeycloakUserSyncServiceImpl(InMemoryUserRepository(transactions, *users), keycloak, transactions)
        .syncBlockedStates()
}
