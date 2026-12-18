package cz.feicargo.order.api.rest

import cz.feicargo.cargotype.api.rest.dto.CargoTypeDTO
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.order.api.rest.dto.OrderDTO
import cz.feicargo.order.api.rest.dto.response.PaginatedOrderResponseDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestOrder
import cz.feicargo.util.TestTrainSet
import cz.feicargo.util.TestUser
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchOrdersE2ETest : E2ETest() {
    @Test
    fun `return only own orders to customer`() =
        e2eTest { client ->
            val response = client.search()

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedOrderResponseDTO>().also { page ->
                assertEquals(0, page.page)
                assertEquals(PageRequest.DEFAULT_SIZE, page.size)
                assertEquals(4, page.totalCount)
                assertEquals(1, page.totalPages)
                assertEquals(TestOrder.OF_HARRY, page.ids())
                assertTrue(page.items.all { it.userId == TestUser.CUSTOMER.id })
                assertNull(page.extend)
            }
        }

    @Test
    fun `return own orders to customer filtering by own ID`() =
        e2eTest { client ->
            val response = client.search(userId = TestUser.CUSTOMER.id)

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(TestOrder.OF_HARRY, response.body<PaginatedOrderResponseDTO>().ids())
        }

    @Test
    fun `reject customer searching orders of another user`() =
        e2eTest { client ->
            val response = client.search(userId = TestUser.OTHER_CUSTOMER.id)

            assertEquals(HttpStatusCode.Forbidden, response.status)
        }

    @Test
    fun `return orders of all users to admin`() =
        e2eTest { client ->
            val response = client.search(user = TestUser.ADMIN)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedOrderResponseDTO>().also { page ->
                assertEquals(7, page.totalCount)
                assertEquals(TestOrder.OF_HARRY + TestOrder.OF_RON, page.ids())
            }
        }

    @Test
    fun `return orders of given user to admin`() =
        e2eTest { client ->
            val response = client.search(user = TestUser.ADMIN, userId = TestUser.OTHER_CUSTOMER.id)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedOrderResponseDTO>().also { page ->
                assertEquals(3, page.totalCount)
                assertEquals(TestOrder.OF_RON, page.ids())
            }
        }

    @Test
    fun `treat blank user ID as search without filter`() =
        e2eTest { client ->
            val response = client.search(user = TestUser.ADMIN, userId = " ")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(7, response.body<PaginatedOrderResponseDTO>().totalCount)
        }

    @Test
    fun `return orders by pages without overlap`() =
        e2eTest { client ->
            val first = client.search(user = TestUser.ADMIN, page = 0, size = 4).body<PaginatedOrderResponseDTO>()
            val second = client.search(user = TestUser.ADMIN, page = 1, size = 4).body<PaginatedOrderResponseDTO>()

            assertEquals(7, first.totalCount)
            assertEquals(2, first.totalPages)
            assertEquals(4, first.items.size)
            assertEquals(1, second.page)
            assertEquals(3, second.items.size)
            assertEquals(TestOrder.OF_HARRY + TestOrder.OF_RON, first.ids() + second.ids())
        }

    @Test
    fun `return empty page beyond last page`() =
        e2eTest { client ->
            val response = client.search(page = 1000)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedOrderResponseDTO>().also { page ->
                assertEquals(4, page.totalCount)
                assertTrue(page.items.isEmpty())
            }
        }

    @Test
    fun `return empty page to user without orders`() =
        e2eTest { client ->
            val response =
                client.search(user = TestUser.ADMIN, userId = TestUser.ADMIN.id, includes = arrayOf("station"))

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedOrderResponseDTO>().also { page ->
                assertEquals(0, page.totalCount)
                assertEquals(0, page.totalPages)
                assertTrue(page.items.isEmpty())
                assertNull(page.extend)
            }
        }

    @Test
    fun `return requested related data of found orders`() =
        e2eTest { client ->
            val response = client.search(includes = arrayOf("trainSet", "cargoType", "station", "user"))

            assertEquals(HttpStatusCode.OK, response.status)
            assertNotNull(response.body<PaginatedOrderResponseDTO>().extend).also { extend ->
                assertEquals(
                    setOf(TestTrainSet.DELIVERED, TestTrainSet.SHARED),
                    extend.trainSets?.map { it.id }?.toSet(),
                )
                assertEquals(
                    setOf(CargoTypeDTO(1, "WOOD"), CargoTypeDTO(2, "COAL"), CargoTypeDTO(5, "LIQUID_CHEMICALS")),
                    extend.cargoTypes?.toSet(),
                )
                assertEquals(
                    setOf(
                        "Praha hlavní nádraží",
                        "Pardubice hlavní nádraží",
                        "Brno hlavní nádraží",
                        "Ostrava hlavní nádraží",
                        "Plzeň hlavní nádraží",
                    ),
                    extend.stations?.map { it.name }?.toSet(),
                )
                assertEquals(listOf(TestUser.CUSTOMER.id), extend.users?.map { it.id })
            }
        }

    @Test
    fun `return only those related data which were requested`() =
        e2eTest { client ->
            val response = client.search(includes = arrayOf("cargoType", "unknown"))

            assertEquals(HttpStatusCode.OK, response.status)
            assertNotNull(response.body<PaginatedOrderResponseDTO>().extend).also { extend ->
                assertEquals(3, extend.cargoTypes?.size)
                assertNull(extend.trainSets)
                assertNull(extend.stations)
                assertNull(extend.users)
            }
        }

    @Test
    fun `reject invalid user ID`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.search(userId = "abc").status)
        }

    @Test
    fun `reject invalid pagination`() =
        e2eTest { client ->
            assertBadRequest("Page must be greater than or equal to 0.", client.search(page = -1))
            assertBadRequest("Page size must be between 1 and 100.", client.search(size = 0))
            assertBadRequest("Page size must be between 1 and 100.", client.search(size = 101))
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.get(URL).status)
        }

    private fun PaginatedOrderResponseDTO.ids() = items.map(OrderDTO::id).toSet()

    private suspend fun HttpClient.search(
        user: TestUser = TestUser.CUSTOMER,
        userId: String? = null,
        page: Int? = null,
        size: Int? = null,
        includes: Array<String> = emptyArray(),
    ): HttpResponse =
        get(URL) {
            authenticateAs(user)
            userId?.let { parameter("userId", it) }
            page?.let { parameter("page", it) }
            size?.let { parameter("size", it) }
            if (includes.isNotEmpty()) include(*includes)
        }

    private companion object {
        const val URL = "/api/orders/search"
    }
}
