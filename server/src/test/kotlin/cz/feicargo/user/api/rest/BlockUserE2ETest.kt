package cz.feicargo.user.api.rest

import cz.feicargo.user.api.rest.dto.request.BlockUserRequestDTO
import cz.feicargo.user.api.rest.dto.request.BlockUserResponseDTO
import cz.feicargo.user.api.rest.dto.response.PaginatedUserResponseDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.FakeKeycloak
import cz.feicargo.util.TestUser
import cz.feicargo.util.UNKNOWN_ID
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlockUserE2ETest : E2ETest() {
    @Test
    fun `block user in database and Keycloak`() =
        e2eTest { client ->
            val response = client.setBlocked(TestUser.CUSTOMER.id, true)

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(BlockUserResponseDTO(TestUser.CUSTOMER.id, isBlocked = true), response.body())
            assertTrue(client.isBlocked(TestUser.CUSTOMER))
            assertFalse(client.isBlocked(TestUser.OTHER_CUSTOMER))
            assertEquals(false, FakeKeycloak.isEnabled(TestUser.CUSTOMER))
            assertTrue(FakeKeycloak.isLoggedOut(TestUser.CUSTOMER))
        }

    @Test
    fun `reject requests of blocked user until unblocked`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.OK, client.getCargoTypes(TestUser.CUSTOMER).status)

            client.setBlocked(TestUser.CUSTOMER.id, true)
            assertEquals(HttpStatusCode.Forbidden, client.getCargoTypes(TestUser.CUSTOMER).status)

            client.setBlocked(TestUser.CUSTOMER.id, false)
            assertEquals(HttpStatusCode.OK, client.getCargoTypes(TestUser.CUSTOMER).status)
        }

    @Test
    fun `unblock user in database and Keycloak`() =
        e2eTest { client ->
            client.setBlocked(TestUser.CUSTOMER.id, true)
            val response = client.setBlocked(TestUser.CUSTOMER.id, false)

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(BlockUserResponseDTO(TestUser.CUSTOMER.id, isBlocked = false), response.body())
            assertFalse(client.isBlocked(TestUser.CUSTOMER))
            assertEquals(true, FakeKeycloak.isEnabled(TestUser.CUSTOMER))
        }

    @Test
    fun `block user who does not exist in Keycloak`() =
        e2eTest { client ->
            FakeKeycloak.removeUser(TestUser.CUSTOMER)

            assertEquals(HttpStatusCode.OK, client.setBlocked(TestUser.CUSTOMER.id, true).status)
            assertTrue(client.isBlocked(TestUser.CUSTOMER))
        }

    @Test
    fun `revert block when Keycloak is unavailable`() =
        e2eTest { client ->
            FakeKeycloak.isAvailable = false

            assertEquals(HttpStatusCode.BadGateway, client.setBlocked(TestUser.CUSTOMER.id, true).status)
            assertFalse(client.isBlocked(TestUser.CUSTOMER))
        }

    @Test
    fun `reject admin blocking own account`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.setBlocked(TestUser.ADMIN.id, true).status)
            assertEquals(HttpStatusCode.OK, client.getCargoTypes(TestUser.ADMIN).status)
            assertEquals(true, FakeKeycloak.isEnabled(TestUser.ADMIN))
        }

    @Test
    fun `return not found for unknown user`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.NotFound, client.setBlocked(UNKNOWN_ID, true).status)
        }

    @Test
    fun `reject invalid user ID`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.setBlocked("abc", true).status)
        }

    @Test
    fun `reject malformed body`() =
        e2eTest { client ->
            val response =
                client.patch(url(TestUser.CUSTOMER.id)) {
                    authenticateAs(TestUser.ADMIN)
                    jsonBody(mapOf("isBlocked" to "maybe"))
                }

            assertBadRequest("Malformed request body.", response)
        }

    @Test
    fun `reject customer`() =
        e2eTest { client ->
            val response = client.setBlocked(TestUser.OTHER_CUSTOMER.id, true, user = TestUser.CUSTOMER)

            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertFalse(client.isBlocked(TestUser.OTHER_CUSTOMER))
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            val response = client.patch(url(TestUser.CUSTOMER.id)) { jsonBody(BlockUserRequestDTO(isBlocked = true)) }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    private fun url(id: String) = "/api/users/$id/block"

    private suspend fun HttpClient.setBlocked(
        id: String,
        isBlocked: Boolean,
        user: TestUser = TestUser.ADMIN,
    ): HttpResponse =
        patch(url(id)) {
            authenticateAs(user)
            jsonBody(BlockUserRequestDTO(isBlocked))
        }

    private suspend fun HttpClient.isBlocked(user: TestUser): Boolean =
        get("/api/users/search") { authenticateAs(TestUser.ADMIN) }
            .body<PaginatedUserResponseDTO>()
            .items
            .single { it.id == user.id }
            .isBlocked

    private suspend fun HttpClient.getCargoTypes(user: TestUser) = get("/api/cargo-types/all") { authenticateAs(user) }
}
