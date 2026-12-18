package cz.feicargo.order.api.rest

import cz.feicargo.cargotype.api.rest.dto.CargoTypeDTO
import cz.feicargo.order.api.rest.dto.request.OrderCalculateRequestDTO
import cz.feicargo.order.api.rest.dto.response.OrderCalculateResponseDTO
import cz.feicargo.order.api.rest.dto.response.OrderPriceBreakdownDTO
import cz.feicargo.order.api.rest.dto.response.PaginatedOrderResponseDTO
import cz.feicargo.order.api.rest.dto.response.RemainingWagonCapacityDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestStation
import cz.feicargo.util.TestUser
import cz.feicargo.util.UNKNOWN_ID
import cz.feicargo.wagon.api.rest.dto.WagonDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals

class CalculateOrderE2ETest : E2ETest() {
    @Test
    fun `calculate price, wagons and route`() =
        e2eTest { client ->
            val response = client.calculate(REQUEST)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<OrderCalculateResponseDTO>().also { result ->
                assertEquals(TestStation.PARDUBICE, result.route.first())
                assertEquals(TestStation.PRELOUC, result.route.last())
                assertEquals(EXPECTED_RESULT, result.copy(route = emptyList()))
            }
        }

    @Test
    fun `calculate wagon count by volume when it is decisive`() =
        e2eTest { client ->
            val result = client.calculate(REQUEST.copy(volume = 300.0)).body<OrderCalculateResponseDTO>()

            // Eaos: 300 m3 / 72 m3 → 5 vagónů, hmotnostně by stačily 2
            assertEquals(5, result.wagonCount)
            assertEquals(RemainingWagonCapacityDTO(weight = 189.5, volume = 60.0), result.remainingWagonCapacity)
        }

    @Test
    fun `choose wagon by cargo type`() =
        e2eTest { client ->
            val wagonNames =
                (1L..5L).associateWith { cargoTypeId ->
                    client
                        .calculate(REQUEST.copy(cargoTypeId = cargoTypeId))
                        .body<OrderCalculateResponseDTO>()
                        .wagon.name
                }

            assertEquals(mapOf(1L to "Roos", 2L to "Eaos", 3L to "Falns", 4L to "Tadns", 5L to "Zacns"), wagonNames)
        }

    @Test
    fun `return railway nodes of route when requested`() =
        e2eTest { client ->
            val result = client.calculate(REQUEST, includes = arrayOf("railwayNode")).body<OrderCalculateResponseDTO>()

            assertEquals(
                result.route.toSet(),
                result.extend
                    ?.railwayNodes
                    ?.map { it.id }
                    ?.toSet(),
            )
        }

    @Test
    fun `calculate for admin`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.OK, client.calculate(REQUEST, user = TestUser.ADMIN).status)
        }

    @Test
    fun `create no order by calculation`() =
        e2eTest { client ->
            client.calculate(REQUEST)

            val orders = client.get("/api/orders/search") { authenticateAs(TestUser.CUSTOMER) }
            assertEquals(4, orders.body<PaginatedOrderResponseDTO>().totalCount)
        }

    @Test
    fun `reject same origin and destination`() =
        e2eTest { client ->
            assertBadRequest(
                "Origin and destination stations must be different.",
                client.calculate(REQUEST.copy(stationTo = REQUEST.stationFrom)),
            )
        }

    @Test
    fun `reject unknown station`() =
        e2eTest { client ->
            assertBadRequest(
                "No railway route found between the selected stations.",
                client.calculate(REQUEST.copy(stationTo = UNKNOWN_ID)),
            )
        }

    @Test
    fun `reject invalid station ID`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.calculate(REQUEST.copy(stationFrom = "abc")).status)
        }

    @Test
    fun `reject unknown cargo type`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.calculate(REQUEST.copy(cargoTypeId = 99)).status)
        }

    @Test
    fun `reject volume out of range or step`() =
        e2eTest { client ->
            listOf(0.5, 3000.5).forEach { volume ->
                assertBadRequest(
                    "Cargo volume must be between 1.0 and 3000.0 m3.",
                    client.calculate(REQUEST.copy(volume = volume)),
                )
            }
            assertBadRequest(
                "Cargo volume must be in increments of 0.5 m3.",
                client.calculate(REQUEST.copy(volume = 10.3)),
            )
        }

    @Test
    fun `reject weight out of range or step`() =
        e2eTest { client ->
            listOf(0.5, 1500.5).forEach { weight ->
                assertBadRequest(
                    "Cargo weight must be between 1.0 and 1500.0 t.",
                    client.calculate(REQUEST.copy(weight = weight)),
                )
            }
            assertBadRequest(
                "Cargo weight must be in increments of 0.5 t.",
                client.calculate(REQUEST.copy(weight = 10.3)),
            )
        }

    @Test
    fun `reject malformed body`() =
        e2eTest { client ->
            val response =
                client.post(URL) {
                    authenticateAs(TestUser.CUSTOMER)
                    jsonBody(mapOf("stationFrom" to TestStation.PARDUBICE))
                }

            assertBadRequest("Malformed request body.", response)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.post(URL) { jsonBody(REQUEST) }.status)
        }

    private suspend fun HttpClient.calculate(
        request: OrderCalculateRequestDTO,
        user: TestUser = TestUser.CUSTOMER,
        includes: Array<String> = emptyArray(),
    ): HttpResponse =
        post(URL) {
            authenticateAs(user)
            if (includes.isNotEmpty()) include(*includes)
            jsonBody(request)
        }

    private companion object {
        const val URL = "/api/orders/calculate"

        val REQUEST =
            OrderCalculateRequestDTO(
                stationFrom = TestStation.PARDUBICE,
                stationTo = TestStation.PRELOUC,
                cargoTypeId = 2,
                volume = 100.0,
                weight = 100.5,
            )

        // Trasa 13,25 km, 2 vagóny Eaos, hrubá hmotnost 100,5 + 2 × 22 = 144,5 t
        val EXPECTED_RESULT =
            OrderCalculateResponseDTO(
                totalPrice = 52481.51,
                priceBreakdown =
                    OrderPriceBreakdownDTO(
                        wagonFixedPrice = 4000.0,
                        wagonDistancePrice = 251.75,
                        wagonsTotalPrice = 4251.75,
                        energyPrice = 229.76,
                        maxLocomotivePrice = 48000.0,
                    ),
                routeLengthKm = 13.25,
                wagonCount = 2,
                remainingWagonCapacity = RemainingWagonCapacityDTO(weight = 15.5, volume = 44.0),
                wagon = WagonDTO(2, "Eaos", 2000.0),
                cargoType = CargoTypeDTO(2, "COAL"),
                route = emptyList(),
            )
    }
}
