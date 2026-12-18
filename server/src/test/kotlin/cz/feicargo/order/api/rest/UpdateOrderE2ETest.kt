package cz.feicargo.order.api.rest

import cz.feicargo.order.api.rest.dto.request.OrderRequestDTO
import cz.feicargo.order.api.rest.dto.response.OrderDetailResponseDTO
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestEmailSender
import cz.feicargo.util.TestOrder
import cz.feicargo.util.TestStation
import cz.feicargo.util.TestUser
import cz.feicargo.util.UNKNOWN_ID
import cz.feicargo.util.daysFromNow
import cz.feicargo.util.orderRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class UpdateOrderE2ETest : E2ETest() {
    @Test
    fun `update own order in queue`() =
        e2eTest { client ->
            val original = client.getDetail(TestOrder.HARRY_IN_QUEUE).order
            val request = orderRequest(name = "  Upravená objednávka ")
            val response = client.update(TestOrder.HARRY_IN_QUEUE, request)

            assertEquals(HttpStatusCode.OK, response.status)
            val updated = response.body<OrderDetailResponseDTO>()
            updated.order.also { order ->
                assertEquals(original.id, order.id)
                assertEquals(original.userId, order.userId)
                assertEquals(original.code, order.code)
                assertEquals(OrderStatus.IN_QUEUE, order.status)
                assertEquals("Upravená objednávka", order.name)
                assertEquals(request.preferredDeparture, order.preferredDeparture)
                assertEquals(request.preferredArrival, order.preferredArrival)
                assertNotEquals(original.totalPrice, order.totalPrice)
            }
            assertNotNull(updated.order.route).also { route ->
                assertEquals(original.route?.id, route.id)
                assertEquals(TestStation.PARDUBICE, route.stationFrom)
                assertEquals(TestStation.PRELOUC, route.stationTo)
                assertEquals(TestStation.PARDUBICE, route.route.first())
                assertEquals(TestStation.PRELOUC, route.route.last())
            }
            assertNotNull(updated.order.cargo).also { cargo ->
                assertEquals(original.cargo?.id, cargo.id)
                assertEquals(2, cargo.cargoTypeId)
                assertEquals(100.0, cargo.volume)
                assertEquals(100.5, cargo.weight)
                assertEquals(2, cargo.wagonId)
                assertEquals(2, cargo.wagonCount)
            }

            val detail = client.getDetail(TestOrder.HARRY_IN_QUEUE)
            assertEquals(updated.order, detail.order)
            assertEquals(updated.routeLengthKm, detail.routeLengthKm)
            assertEquals(listOf(OrderStatus.IN_QUEUE), detail.statusHistory.map { it.status })
        }

    @Test
    fun `update order of customer by admin and notify customer`() =
        e2eTest { client ->
            val response = client.update(TestOrder.RON_IN_QUEUE, orderRequest(), user = TestUser.ADMIN)

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(TestUser.OTHER_CUSTOMER.id, response.body<OrderDetailResponseDTO>().order.userId)
            TestEmailSender.awaitEmail().also { email ->
                assertEquals(TestUser.OTHER_CUSTOMER.email, email.toEmail)
                assertContains(email.subject, "ORD-2026-007")
                assertContains(email.subject, "byla upravena")
                assertContains(email.body, "Pardubice hlavní nádraží → Přelouč")
            }
        }

    @Test
    fun `keep original departure even when it is too close for new order`() =
        e2eTest { client ->
            val request =
                orderRequest(preferredDeparture = ORIGINAL_DEPARTURE, preferredArrival = "2026-12-22T07:00:00Z")
            val response = client.update(TestOrder.HARRY_IN_QUEUE, request)

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(ORIGINAL_DEPARTURE, response.body<OrderDetailResponseDTO>().order.preferredDeparture)
        }

    @Test
    fun `reject departure earlier than close original one`() =
        e2eTest { client ->
            assertRejected(
                client,
                "Preferred departure cannot be moved earlier than the original departure.",
                orderRequest(preferredDeparture = "2026-12-19T06:59:00Z"),
            )
        }

    @Test
    fun `reject invalid values and keep original order`() =
        e2eTest { client ->
            assertRejected(client, "Order name must not be blank.", orderRequest(name = " "))
            assertRejected(
                client,
                "Preferred arrival must be at least 3 days after preferred departure.",
                orderRequest(preferredArrival = daysFromNow(32).toString()),
            )
            assertRejected(
                client,
                "Origin and destination stations must be different.",
                orderRequest(stationTo = TestStation.PARDUBICE),
            )
            assertRejected(
                client,
                "Cargo weight must be in increments of 0.5 t.",
                orderRequest(weight = 10.3),
            )
        }

    @Test
    fun `reject malformed body`() =
        e2eTest { client ->
            val response =
                client.put("$URL/${TestOrder.HARRY_IN_QUEUE}") {
                    authenticateAs(TestUser.CUSTOMER)
                    jsonBody(mapOf("name" to "Uhlí"))
                }

            assertBadRequest("Malformed request body.", response)
        }

    @Test
    fun `reject customer updating order of another user`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Forbidden, client.update(TestOrder.RON_IN_QUEUE, orderRequest()).status)
            assertEquals("Štěrk Pardubice – Brno", client.getDetail(TestOrder.RON_IN_QUEUE).order.name)
        }

    @Test
    fun `reject update of order which is not in queue`() =
        e2eTest { client ->
            client.post("$URL/${TestOrder.HARRY_IN_QUEUE}/cancel") { authenticateAs(TestUser.CUSTOMER) }

            listOf(
                TestOrder.HARRY_DELIVERED,
                TestOrder.HARRY_IN_TRANSIT,
                TestOrder.RON_CONFIRMED,
                TestOrder.HARRY_IN_QUEUE,
            ).forEach { id ->
                assertEquals(HttpStatusCode.Conflict, client.update(id, orderRequest(), user = TestUser.ADMIN).status)
            }
        }

    @Test
    fun `return not found for unknown order`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.NotFound, client.update(UNKNOWN_ID, orderRequest()).status)
        }

    @Test
    fun `reject invalid order ID`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.update("abc", orderRequest()).status)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            val response = client.put("$URL/${TestOrder.HARRY_IN_QUEUE}") { jsonBody(orderRequest()) }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    private suspend fun assertRejected(
        client: HttpClient,
        message: String,
        request: OrderRequestDTO,
    ) {
        val original = client.getDetail(TestOrder.HARRY_IN_QUEUE)

        assertBadRequest(message, client.update(TestOrder.HARRY_IN_QUEUE, request))
        assertEquals(original, client.getDetail(TestOrder.HARRY_IN_QUEUE))
    }

    private suspend fun HttpClient.update(
        id: String,
        request: OrderRequestDTO,
        user: TestUser = TestUser.CUSTOMER,
    ): HttpResponse =
        put("$URL/$id") {
            authenticateAs(user)
            jsonBody(request)
        }

    private suspend fun HttpClient.getDetail(id: String): OrderDetailResponseDTO = get("$URL/$id") { authenticateAs(TestUser.ADMIN) }.body()

    private companion object {
        const val URL = "/api/orders"
        const val ORIGINAL_DEPARTURE = "2026-12-19T07:00:00Z"
    }
}
