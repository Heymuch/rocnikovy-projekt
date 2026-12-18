package cz.feicargo.station.api.rest

import cz.feicargo.application.ErrorResponseDTO
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.station.api.rest.dto.StationDTO
import cz.feicargo.station.api.rest.dto.response.PaginatedStationResponseDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestUser
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class SearchForStationsE2ETest : E2ETest() {
    @Test
    fun `return first page of all stations with default pagination`() =
        e2eTest { client ->
            val response = client.search()

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedStationResponseDTO>().also { page ->
                assertEquals(0, page.page)
                assertEquals(PageRequest.DEFAULT_SIZE, page.size)
                assertEquals(STATION_COUNT.toLong(), page.totalCount)
                assertEquals(pageCount(PageRequest.DEFAULT_SIZE), page.totalPages)
                assertEquals(PageRequest.DEFAULT_SIZE, page.items.size)
                assertEquals(
                    PageRequest.DEFAULT_SIZE,
                    page.items
                        .map(StationDTO::id)
                        .toSet()
                        .size,
                )
            }
        }

    @Test
    fun `return stations to admin`() =
        e2eTest { client ->
            val response = client.search(user = TestUser.ADMIN)

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(STATION_COUNT.toLong(), response.body<PaginatedStationResponseDTO>().totalCount)
        }

    @Test
    fun `treat blank query as search for all stations`() =
        e2eTest { client ->
            val response = client.search(query = "   ")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(STATION_COUNT.toLong(), response.body<PaginatedStationResponseDTO>().totalCount)
        }

    @Test
    fun `return following page without overlap with previous one`() =
        e2eTest { client ->
            val first = client.search(page = 0, size = 5).body<PaginatedStationResponseDTO>()
            val second = client.search(page = 1, size = 5).body<PaginatedStationResponseDTO>()

            assertEquals(1, second.page)
            assertEquals(5, second.size)
            assertEquals(5, second.items.size)
            assertTrue(first.items.intersect(second.items.toSet()).isEmpty())
        }

    @Test
    fun `return last incomplete page`() =
        e2eTest { client ->
            val response = client.search(page = STATION_COUNT / 10, size = 10)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedStationResponseDTO>().also { page ->
                assertEquals(pageCount(10), page.totalPages)
                assertEquals(STATION_COUNT % 10, page.items.size)
            }
        }

    @Test
    fun `return empty page beyond last page`() =
        e2eTest { client ->
            val response = client.search(page = 1000, size = PageRequest.MAX_SIZE)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedStationResponseDTO>().also { page ->
                assertEquals(STATION_COUNT.toLong(), page.totalCount)
                assertTrue(page.items.isEmpty())
            }
        }

    @Test
    fun `search stations by fulltext without diacritics and with prefix`() =
        e2eTest { client ->
            val response = client.search(query = "plzen")

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedStationResponseDTO>().also { page ->
                assertEquals(3, page.totalCount)
                assertEquals(1, page.totalPages)
                assertEquals(
                    setOf("Plzeň hlavní nádraží", "Plzeň-Křimice", "Starý Plzenec"),
                    page.items.map(StationDTO::name).toSet(),
                )
            }
        }

    @Test
    fun `search stations by fulltext with pagination`() =
        e2eTest { client ->
            val first = client.search(query = "plzen", page = 0, size = 2).body<PaginatedStationResponseDTO>()
            val second = client.search(query = "plzen", page = 1, size = 2).body<PaginatedStationResponseDTO>()

            assertEquals(3, first.totalCount)
            assertEquals(2, first.totalPages)
            assertEquals(2, first.items.size)
            assertEquals(1, second.items.size)
            assertEquals(3, (first.items + second.items).toSet().size)
        }

    @Test
    fun `search station by fulltext with exact match`() =
        e2eTest { client ->
            val response = client.search(query = "pardubice hlavni")

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedStationResponseDTO>().also { page ->
                assertEquals(1, page.totalCount)
                assertEquals(listOf(PARDUBICE_HL_N), page.items)
            }
        }

    @Test
    fun `search no stations by unknown fulltext`() =
        e2eTest { client ->
            val response = client.search(query = "neexistujicistanice")

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedStationResponseDTO>().also { page ->
                assertEquals(0, page.totalCount)
                assertEquals(0, page.totalPages)
                assertTrue(page.items.isEmpty())
            }
        }

    @Test
    fun `search no stations by fulltext without letters or digits`() =
        e2eTest { client ->
            val response = client.search(query = " -&|!:*' ")

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<PaginatedStationResponseDTO>().also { page ->
                assertEquals(0, page.totalCount)
                assertTrue(page.items.isEmpty())
            }
        }

    @Test
    fun `reject negative page`() =
        e2eTest { client ->
            val response = client.search(page = -1)

            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertEquals("Page must be greater than or equal to 0.", response.body<ErrorResponseDTO>().message)
        }

    @Test
    fun `reject zero page size`() =
        e2eTest { client ->
            val response = client.search(size = 0)

            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertEquals(INVALID_SIZE_MESSAGE, response.body<ErrorResponseDTO>().message)
        }

    @Test
    fun `reject page size over maximum`() =
        e2eTest { client ->
            val response = client.search(size = PageRequest.MAX_SIZE + 1)

            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertEquals(INVALID_SIZE_MESSAGE, response.body<ErrorResponseDTO>().message)
        }

    @Test
    fun `reject non-numeric page`() =
        e2eTest { client ->
            val response =
                client.get(URL) {
                    authenticateAs(TestUser.CUSTOMER)
                    parameter("page", "abc")
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            val response = client.get(URL)

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    private suspend fun HttpClient.search(
        query: String? = null,
        page: Int? = null,
        size: Int? = null,
        user: TestUser = TestUser.CUSTOMER,
    ): HttpResponse =
        get(URL) {
            authenticateAs(user)
            query?.let { parameter("query", it) }
            page?.let { parameter("page", it) }
            size?.let { parameter("size", it) }
        }

    private fun pageCount(size: Int) = (STATION_COUNT + size - 1) / size

    private companion object {
        const val URL = "/api/stations/search"

        // Počet stanic v migraci V01_00_30__insert_stations.sql
        const val STATION_COUNT = 1119

        const val INVALID_SIZE_MESSAGE = "Page size must be between 1 and ${PageRequest.MAX_SIZE}."

        val PARDUBICE_HL_N =
            StationDTO(
                id = Uuid.parse("69fc8ac3-3141-5781-943c-7f9415eae880"),
                name = "Pardubice hlavní nádraží",
            )
    }
}
