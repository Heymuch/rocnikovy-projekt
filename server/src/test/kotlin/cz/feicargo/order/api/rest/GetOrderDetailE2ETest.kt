package cz.feicargo.order.api.rest

import cz.feicargo.cargotype.api.rest.dto.CargoTypeDTO
import cz.feicargo.order.api.rest.dto.OrderCargoDTO
import cz.feicargo.order.api.rest.dto.OrderDTO
import cz.feicargo.order.api.rest.dto.OrderRouteDTO
import cz.feicargo.order.api.rest.dto.response.OrderDetailResponseDTO
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.user.api.rest.dto.UserDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestOrder
import cz.feicargo.util.TestStation
import cz.feicargo.util.TestTrainSet
import cz.feicargo.util.TestUser
import cz.feicargo.util.UNKNOWN_ID
import cz.feicargo.wagon.api.rest.dto.WagonDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GetOrderDetailE2ETest : E2ETest() {
    @Test
    fun `return detail of own order to customer`() =
        e2eTest { client ->
            val response = client.getDetail(TestOrder.HARRY_DELIVERED)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<OrderDetailResponseDTO>().also { detail ->
                val route = assertNotNull(detail.order.route)

                // Uzly trasy počítá migrace, proto se kontrolují jen její konce
                assertEquals(TestStation.PRAHA, route.route.first())
                assertEquals(TestStation.OSTRAVA, route.route.last())
                assertEquals(DELIVERED_ORDER, detail.order.copy(route = route.copy(route = emptyList())))

                // Praha – Ostrava má po železnici přibližně 350 km
                assertTrue(assertNotNull(detail.routeLengthKm) in 330.0..380.0)
                assertNull(detail.extend)
            }
        }

    @Test
    fun `return status history from oldest change`() =
        e2eTest { client ->
            val detail = client.getDetail(TestOrder.HARRY_DELIVERED).body<OrderDetailResponseDTO>()

            assertEquals(
                listOf(
                    OrderStatus.IN_QUEUE to "2026-11-16T08:00:00Z",
                    OrderStatus.CONFIRMED to "2026-11-18T13:20:00Z",
                    OrderStatus.IN_TRANSIT to "2026-11-24T07:05:00Z",
                    OrderStatus.DELIVERED to "2026-11-24T13:35:00Z",
                ),
                detail.statusHistory.map { it.status to it.changedAt },
            )
        }

    @Test
    fun `return order without train set when it is in queue`() =
        e2eTest { client ->
            val order = client.getDetail(TestOrder.HARRY_IN_QUEUE).body<OrderDetailResponseDTO>().order

            assertEquals(OrderStatus.IN_QUEUE, order.status)
            assertNull(order.trainSetId)
            assertNull(order.loadDate)
            assertNull(order.unloadDate)
        }

    @Test
    fun `return detail of any order to admin`() =
        e2eTest { client ->
            val response = client.getDetail(TestOrder.RON_CONFIRMED, user = TestUser.ADMIN)

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(TestUser.OTHER_CUSTOMER.id, response.body<OrderDetailResponseDTO>().order.userId)
        }

    @Test
    fun `return requested related data`() =
        e2eTest { client ->
            val response =
                client.getDetail(
                    TestOrder.HARRY_DELIVERED,
                    includes = arrayOf("trainSet", "cargoType", "station", "wagon", "user", "railwayNode"),
                )

            assertEquals(HttpStatusCode.OK, response.status)
            val detail = response.body<OrderDetailResponseDTO>()
            assertNotNull(detail.extend).also { extend ->
                assertEquals(listOf(TestTrainSet.DELIVERED), extend.trainSets?.map { it.id })
                assertEquals(listOf(CargoTypeDTO(1, "WOOD")), extend.cargoTypes)
                assertEquals(
                    setOf("Praha hlavní nádraží", "Ostrava hlavní nádraží"),
                    extend.stations?.map { it.name }?.toSet(),
                )
                assertEquals(listOf(WagonDTO(1, "Roos", 1800.0)), extend.wagons)
                assertEquals(
                    listOf(UserDTO(TestUser.CUSTOMER.id, TestUser.CUSTOMER.username, TestUser.CUSTOMER.email)),
                    extend.users,
                )
                assertEquals(
                    detail.order.route
                        ?.route
                        ?.toSet(),
                    extend.railwayNodes?.map { it.id }?.toSet(),
                )
            }
        }

    @Test
    fun `return only those related data which were requested`() =
        e2eTest { client ->
            val detail =
                client.getDetail(TestOrder.HARRY_DELIVERED, includes = arrayOf("wagon")).body<OrderDetailResponseDTO>()

            assertNotNull(detail.extend).also { extend ->
                assertEquals(1, extend.wagons?.size)
                assertNull(extend.trainSets)
                assertNull(extend.cargoTypes)
                assertNull(extend.stations)
                assertNull(extend.users)
                assertNull(extend.railwayNodes)
            }
        }

    @Test
    fun `reject customer viewing order of another user`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Forbidden, client.getDetail(TestOrder.RON_IN_QUEUE).status)
        }

    @Test
    fun `return not found for unknown order`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.NotFound, client.getDetail(UNKNOWN_ID).status)
        }

    @Test
    fun `reject invalid order ID`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.getDetail("abc").status)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.get("$URL/${TestOrder.HARRY_DELIVERED}").status)
        }

    private suspend fun HttpClient.getDetail(
        id: String,
        user: TestUser = TestUser.CUSTOMER,
        includes: Array<String> = emptyArray(),
    ): HttpResponse =
        get("$URL/$id") {
            authenticateAs(user)
            if (includes.isNotEmpty()) include(*includes)
        }

    private companion object {
        const val URL = "/api/orders"

        val DELIVERED_ORDER =
            OrderDTO(
                id = TestOrder.HARRY_DELIVERED,
                userId = TestUser.CUSTOMER.id,
                trainSetId = TestTrainSet.DELIVERED,
                name = "Dřevo Praha – Ostrava",
                status = OrderStatus.DELIVERED,
                code = "ORD-2026-001",
                totalPrice = 62450.0,
                locomotivePrice = 21500.0,
                loadDate = "2026-11-23T13:00:00Z",
                unloadDate = "2026-11-24T15:00:00Z",
                preferredDeparture = "2026-11-24T06:00:00Z",
                preferredArrival = "2026-11-24T17:00:00Z",
                route =
                    OrderRouteDTO(
                        id = "dddddddd-dddd-dddd-dddd-ddddddddddd1",
                        stationFrom = TestStation.PRAHA,
                        stationTo = TestStation.OSTRAVA,
                        route = emptyList(),
                    ),
                cargo =
                    OrderCargoDTO(
                        id = "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeee1",
                        cargoTypeId = 1,
                        volume = 210.0,
                        weight = 120.0,
                        wagonId = 1,
                        wagonCount = 3,
                    ),
            )
    }
}
