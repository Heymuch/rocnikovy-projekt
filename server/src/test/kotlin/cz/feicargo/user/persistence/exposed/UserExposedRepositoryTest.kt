package cz.feicargo.user.persistence.exposed

import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import cz.feicargo.util.ExposedRepositoryTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class UserExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: UserRepository = UserExposedRepository()

    @Test
    fun `select all users`() =
        repositoryTest {
            repository.selectAll().also { result ->
                assertEquals(3, result.size)
                assertEquals(setOf(ALBUS, HARRY, RON), result.toSet())
            }
        }

    @Test
    fun `select users by ID`() =
        repositoryTest {
            repository.select(listOf(HARRY.id, RON.id, UNKNOWN_ID)).also { result ->
                assertEquals(setOf(HARRY, RON), result.toSet())
            }
        }

    @Test
    fun `select no users by empty ID list`() =
        repositoryTest {
            repository.select(emptyList()).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `select user by email`() =
        repositoryTest {
            assertEquals(HARRY, repository.select(HARRY.email))
        }

    @Test
    fun `select no user by unknown email`() =
        repositoryTest {
            assertNull(repository.select(User.Email("tom.riddle@example.com")))
        }

    @Test
    fun `search users without excluded one ordered by name`() =
        repositoryTest {
            repository.search(page = 0, size = 10, excludeUserId = HARRY.id.value).also { (items, totalCount) ->
                assertEquals(listOf(ALBUS, RON), items)
                assertEquals(2, totalCount)
            }
        }

    @Test
    fun `search following page of users`() =
        repositoryTest {
            repository.search(page = 1, size = 1, excludeUserId = HARRY.id.value).also { (items, totalCount) ->
                assertEquals(listOf(RON), items)
                assertEquals(2, totalCount)
            }
        }

    @Test
    fun `search no users beyond last page`() =
        repositoryTest {
            repository.search(page = 5, size = 10, excludeUserId = HARRY.id.value).also { (items, totalCount) ->
                assertTrue(items.isEmpty())
                assertEquals(2, totalCount)
            }
        }

    @Test
    fun `block and unblock only given user`() =
        repositoryTest {
            val blocked = HARRY.copy(isBlocked = true)

            assertEquals(blocked, repository.updateBlocked(HARRY.id, true))
            assertEquals(setOf(ALBUS, blocked, RON), repository.selectAll().toSet())

            assertEquals(HARRY, repository.updateBlocked(HARRY.id, false))
            assertEquals(setOf(ALBUS, HARRY, RON), repository.selectAll().toSet())
        }

    @Test
    fun `block no user by invalid ID`() =
        repositoryTest {
            assertNull(repository.updateBlocked(UNKNOWN_ID, true))
        }

    @Test
    fun `upsert new user`() =
        repositoryTest {
            val user =
                User(
                    id = UNKNOWN_ID,
                    email = User.Email("hermione.granger@example.com"),
                    name = User.Name("hermione.granger"),
                    isBlocked = true,
                )

            repository.upsert(user)

            assertEquals(listOf(user), repository.select(listOf(user.id)))
            assertEquals(4, repository.selectAll().size)
        }

    @Test
    fun `upsert existing user without change of blocking`() =
        repositoryTest {
            val renamed =
                HARRY.copy(
                    email = User.Email("the.chosen.one@example.com"),
                    name = User.Name("the.chosen.one"),
                )
            repository.updateBlocked(HARRY.id, true)

            repository.upsert(renamed.copy(isBlocked = false))

            assertEquals(setOf(ALBUS, renamed.copy(isBlocked = true), RON), repository.selectAll().toSet())
        }

    // Uživatelé z migrace V01_00_70__insert_keycloak_users.sql
    private companion object {
        val UNKNOWN_ID = User.Id(Uuid.parse("a1b05d0e-0000-4000-8000-000000000999"))

        val ALBUS = user("a1b05d0e-0000-4000-8000-000000000001", "albus.dumbledore")
        val HARRY = user("a1b05d0e-0000-4000-8000-000000000002", "harry.potter")
        val RON = user("a1b05d0e-0000-4000-8000-000000000003", "ron.weasley")

        fun user(
            id: String,
            name: String,
        ) = User(
            id = User.Id(Uuid.parse(id)),
            email = User.Email("$name@example.com"),
            name = User.Name(name),
            isBlocked = false,
        )
    }
}
