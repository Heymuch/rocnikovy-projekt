package cz.feicargo.trainset.api.rest

import cz.feicargo.commons.page.PageRequest
import cz.feicargo.trainset.api.rest.dto.TrainSetDTO
import cz.feicargo.trainset.api.rest.dto.response.PaginatedTrainSetResponseDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestStation
import cz.feicargo.util.TestTrainSet
import cz.feicargo.util.TestUser
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchTrainSetsE2ETest : E2ETest() {
    @Test
    fun `return all train sets to admin`() =
        e2eTest { client ->
            val response = client.search()

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedTrainSetResponseDTO>().also { page ->
                assertEquals(0, page.page)
                assertEquals(PageRequest.DEFAULT_SIZE, page.size)
                assertEquals(3, page.totalCount)
                assertEquals(1, page.totalPages)
                assertEquals(ALL, page.ids())
                assertContains(page.items, DELIVERED_TRAIN_SET)
                assertNull(page.extend)
            }
        }

    @Test
    fun `return train sets by pages without overlap`() =
        e2eTest { client ->
            val first = client.search(page = 0, size = 2).body<PaginatedTrainSetResponseDTO>()
            val second = client.search(page = 1, size = 2).body<PaginatedTrainSetResponseDTO>()

            assertEquals(2, first.totalPages)
            assertEquals(2, first.items.size)
            assertEquals(1, second.items.size)
            assertEquals(ALL, first.ids() + second.ids())
        }

    @Test
    fun `return empty page beyond last page`() =
        e2eTest { client ->
            val response = client.search(page = 1000)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedTrainSetResponseDTO>().also { page ->
                assertEquals(3, page.totalCount)
                assertTrue(page.items.isEmpty())
            }
        }

    @Test
    fun `return stations when requested`() =
        e2eTest { client ->
            val page = client.search(includes = arrayOf("station")).body<PaginatedTrainSetResponseDTO>()

            assertEquals(
                setOf(TestStation.PRAHA, TestStation.OSTRAVA, TestStation.PLZEN, TestStation.BRNO),
                page.extend
                    ?.stations
                    ?.map { it.id.toString() }
                    ?.toSet(),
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

    private fun PaginatedTrainSetResponseDTO.ids() = items.map(TrainSetDTO::id).toSet()

    private suspend fun HttpClient.search(
        user: TestUser = TestUser.ADMIN,
        page: Int? = null,
        size: Int? = null,
        includes: Array<String> = emptyArray(),
    ): HttpResponse =
        get(URL) {
            authenticateAs(user)
            page?.let { parameter("page", it) }
            size?.let { parameter("size", it) }
            if (includes.isNotEmpty()) include(*includes)
        }

    private companion object {
        const val URL = "/api/train-sets/search"

        val ALL = setOf(TestTrainSet.DELIVERED, TestTrainSet.SHARED, TestTrainSet.CONFIRMED)

        val DELIVERED_TRAIN_SET =
            TrainSetDTO(
                id = TestTrainSet.DELIVERED,
                code = "TRAIN-2026-001",
                locomotiveId = 4,
                stationFromId = TestStation.PRAHA,
                stationToId = TestStation.OSTRAVA,
                departureDate = "2026-11-24T07:00:00Z",
                arrivalDate = "2026-11-24T13:30:00Z",
                expirationDate = "2026-11-24T17:00:00Z",
            )
    }
}
