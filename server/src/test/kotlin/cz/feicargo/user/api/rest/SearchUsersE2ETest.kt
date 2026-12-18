package cz.feicargo.user.api.rest

import cz.feicargo.commons.page.PageRequest
import cz.feicargo.user.api.rest.dto.response.PaginatedUserResponseDTO
import cz.feicargo.user.api.rest.dto.response.UserOverviewDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestDatabase
import cz.feicargo.util.TestOrder
import cz.feicargo.util.TestUser
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchUsersE2ETest : E2ETest() {
    @Test
    fun `return other users with order statistics to admin`() =
        e2eTest { client ->
            val response = client.search()

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(
                PaginatedUserResponseDTO(
                    items = listOf(HARRY, RON),
                    page = 0,
                    size = PageRequest.DEFAULT_SIZE,
                    totalCount = 2,
                    totalPages = 1,
                ),
                response.body<PaginatedUserResponseDTO>(),
            )
        }

    @Test
    fun `return users by pages`() =
        e2eTest { client ->
            val first = client.search(page = 0, size = 1).body<PaginatedUserResponseDTO>()
            val second = client.search(page = 1, size = 1).body<PaginatedUserResponseDTO>()
            val third = client.search(page = 2, size = 1).body<PaginatedUserResponseDTO>()

            assertEquals(2, first.totalPages)
            assertEquals(listOf(HARRY), first.items)
            assertEquals(listOf(RON), second.items)
            assertTrue(third.items.isEmpty())
        }

    @Test
    fun `return user without orders`() =
        e2eTest { client ->
            // První požadavek uživatele ho založí v databázi
            client.get("/api/cargo-types/all") { authenticateAs(TestUser.NEW_CUSTOMER) }

            assertEquals(
                UserOverviewDTO(
                    id = TestUser.NEW_CUSTOMER.id,
                    name = TestUser.NEW_CUSTOMER.username,
                    email = TestUser.NEW_CUSTOMER.email,
                    isBlocked = false,
                    ordersCount = 0,
                    totalSpent = 0.0,
                    lastActivityAt = null,
                ),
                client
                    .search()
                    .body<PaginatedUserResponseDTO>()
                    .items
                    .single { it.id == TestUser.NEW_CUSTOMER.id },
            )
        }

    @Test
    fun `return blocked user`() =
        e2eTest { client ->
            TestDatabase.execute("""update "users" set "is_blocked" = true where "id" = '${HARRY.id}'""")

            assertEquals(
                listOf(HARRY.copy(isBlocked = true), RON),
                client.search().body<PaginatedUserResponseDTO>().items,
            )
        }

    @Test
    fun `leave cancelled order out of spent money`() =
        e2eTest { client ->
            client.post("/api/orders/${TestOrder.RON_IN_QUEUE}/cancel") { authenticateAs(TestUser.OTHER_CUSTOMER) }

            assertEquals(
                listOf(HARRY, RON.copy(totalSpent = 78100.0)),
                client.search().body<PaginatedUserResponseDTO>().items,
            )
        }

    @Test
    fun `reject invalid pagination`() =
        e2eTest { client ->
            assertBadRequest("Page must be greater than or equal to 0.", client.search(page = -1))
            assertBadRequest("Page size must be between 1 and 100.", client.search(size = 0))
            assertBadRequest("Page size must be between 1 and 100.", client.search(size = 101))
        }

    @Test
    fun `reject customer`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Forbidden, client.search(user = TestUser.CUSTOMER).status)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.get(URL).status)
        }

    private suspend fun HttpClient.search(
        user: TestUser = TestUser.ADMIN,
        page: Int? = null,
        size: Int? = null,
    ): HttpResponse =
        get(URL) {
            authenticateAs(user)
            page?.let { parameter("page", it) }
            size?.let { parameter("size", it) }
        }

    private companion object {
        const val URL = "/api/users/search"

        val HARRY =
            UserOverviewDTO(
                id = TestUser.CUSTOMER.id,
                name = TestUser.CUSTOMER.username,
                email = TestUser.CUSTOMER.email,
                isBlocked = false,
                ordersCount = 4,
                totalSpent = 180050.0,
                lastActivityAt = "2026-11-28T07:30:00Z",
            )

        val RON =
            UserOverviewDTO(
                id = TestUser.OTHER_CUSTOMER.id,
                name = TestUser.OTHER_CUSTOMER.username,
                email = TestUser.OTHER_CUSTOMER.email,
                isBlocked = false,
                ordersCount = 3,
                totalSpent = 119950.0,
                lastActivityAt = "2026-11-28T08:15:00Z",
            )
    }
}
