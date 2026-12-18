package cz.feicargo.order.api.rest

import cz.feicargo.order.api.rest.dto.request.OrderCalculateRequestDTO
import cz.feicargo.order.api.rest.dto.request.OrderRequestDTO
import cz.feicargo.order.api.rest.dto.response.OrderCalculateResponseDTO
import cz.feicargo.order.api.rest.dto.response.OrderDetailResponseDTO
import cz.feicargo.order.api.rest.dto.response.PaginatedOrderResponseDTO
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestEmailSender
import cz.feicargo.util.TestStation
import cz.feicargo.util.TestUser
import cz.feicargo.util.daysFromNow
import cz.feicargo.util.orderRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CreateOrderE2ETest : E2ETest() {
    @Test
    fun `create order and put it in queue`() =
        e2eTest { client ->
            val request = orderRequest()
            val response = client.create(request)

            assertEquals(HttpStatusCode.Created, response.status)
            val created = response.body<OrderDetailResponseDTO>()
            created.order.also { order ->
                assertEquals(TestUser.CUSTOMER.id, order.userId)
                assertEquals(request.name, order.name)
                assertEquals(OrderStatus.IN_QUEUE, order.status)
                assertEquals("ORD-${order.id.take(8).uppercase()}", order.code)
                assertEquals(request.preferredDeparture, order.preferredDeparture)
                assertEquals(request.preferredArrival, order.preferredArrival)
                assertNull(order.trainSetId)
                assertNull(order.loadDate)
                assertNull(order.unloadDate)
            }
            assertNotNull(created.order.route).also { route ->
                assertEquals(TestStation.PARDUBICE, route.stationFrom)
                assertEquals(TestStation.PRELOUC, route.stationTo)
                assertEquals(TestStation.PARDUBICE, route.route.first())
                assertEquals(TestStation.PRELOUC, route.route.last())
            }
            assertNotNull(created.order.cargo).also { cargo ->
                assertEquals(2, cargo.cargoTypeId)
                assertEquals(100.0, cargo.volume)
                assertEquals(100.5, cargo.weight)
                assertEquals(2, cargo.wagonId)
                assertEquals(2, cargo.wagonCount)
            }

            val detail = client.getDetail(created.order.id)
            assertEquals(created.order, detail.order)
            assertEquals(created.routeLengthKm, detail.routeLengthKm)
            assertEquals(listOf(OrderStatus.IN_QUEUE), detail.statusHistory.map { it.status })
        }

    @Test
    fun `create order for calculated price`() =
        e2eTest { client ->
            val created = client.create(orderRequest()).body<OrderDetailResponseDTO>()
            val calculation =
                client
                    .post("/api/orders/calculate") {
                        authenticateAs(TestUser.CUSTOMER)
                        jsonBody(
                            OrderCalculateRequestDTO(TestStation.PARDUBICE, TestStation.PRELOUC, 2, 100.0, 100.5),
                        )
                    }.body<OrderCalculateResponseDTO>()

            assertEquals(calculation.totalPrice, created.order.totalPrice)
            assertEquals(calculation.priceBreakdown.maxLocomotivePrice, created.order.locomotivePrice)
            assertEquals(calculation.routeLengthKm, created.routeLengthKm)
        }

    @Test
    fun `notify customer about created order by email`() =
        e2eTest { client ->
            val order = client.create(orderRequest()).body<OrderDetailResponseDTO>().order

            TestEmailSender.awaitEmail().also { email ->
                assertEquals(TestUser.CUSTOMER.email, email.toEmail)
                assertContains(email.subject, order.code)
                assertContains(email.subject, "byla přijata")
                assertContains(email.body, "Pardubice hlavní nádraží → Přelouč")
            }
        }

    @Test
    fun `trim order name`() =
        e2eTest { client ->
            val created = client.create(orderRequest(name = "  Uhlí  ")).body<OrderDetailResponseDTO>()

            assertEquals("Uhlí", client.getDetail(created.order.id).order.name)
        }

    @Test
    fun `create order of customer who is not in database yet`() =
        e2eTest { client ->
            val response = client.create(orderRequest(), user = TestUser.NEW_CUSTOMER)

            assertEquals(HttpStatusCode.Created, response.status)
            assertEquals(TestUser.NEW_CUSTOMER.id, response.body<OrderDetailResponseDTO>().order.userId)
        }

    @Test
    fun `reject invalid name`() =
        e2eTest { client ->
            assertRejected(client, "Order name must not be blank.", orderRequest(name = "  "))
            assertRejected(
                client,
                "Order name must be at most 100 characters long.",
                orderRequest(name = "a".repeat(101)),
            )
        }

    @Test
    fun `reject invalid dates`() =
        e2eTest { client ->
            val departure = daysFromNow(30)

            assertRejected(
                client,
                "Preferred departure must be at least 7 days in the future.",
                orderRequest(preferredDeparture = daysFromNow(5).toString()),
            )
            assertRejected(
                client,
                "Preferred arrival must be after preferred departure.",
                orderRequest(preferredDeparture = "$departure", preferredArrival = "$departure"),
            )
            assertRejected(
                client,
                "Preferred arrival must be at least 3 days after preferred departure.",
                orderRequest(preferredDeparture = "$departure", preferredArrival = "${daysFromNow(32)}"),
            )
            assertRejected(
                client,
                "Invalid date/time format. Expected ISO-8601 (e.g. 2026-12-10T08:00:00Z).",
                orderRequest(preferredDeparture = "10. 12. 2026"),
            )
        }

    @Test
    fun `reject invalid route and cargo`() =
        e2eTest { client ->
            assertRejected(
                client,
                "Origin and destination stations must be different.",
                orderRequest(stationTo = TestStation.PARDUBICE),
            )
            assertRejected(
                client,
                "Cargo volume must be between 1.0 and 3000.0 m3.",
                orderRequest(volume = 0.0),
            )
            assertRejected(
                client,
                "Cargo weight must be between 1.0 and 1500.0 t.",
                orderRequest(weight = 2000.0),
            )
            assertEquals(HttpStatusCode.BadRequest, client.create(orderRequest(cargoTypeId = 99)).status)
            assertEquals(HttpStatusCode.BadRequest, client.create(orderRequest(stationFrom = "abc")).status)
            assertOrderCount(client, 4)
        }

    @Test
    fun `reject malformed body`() =
        e2eTest { client ->
            val response =
                client.post(URL) {
                    authenticateAs(TestUser.CUSTOMER)
                    jsonBody(mapOf("name" to "Uhlí"))
                }

            assertBadRequest("Malformed request body.", response)
        }

    @Test
    fun `reject order created by admin`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Forbidden, client.create(orderRequest(), user = TestUser.ADMIN).status)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.post(URL) { jsonBody(orderRequest()) }.status)
        }

    private suspend fun assertRejected(
        client: HttpClient,
        message: String,
        request: OrderRequestDTO,
    ) {
        assertBadRequest(message, client.create(request))
        assertOrderCount(client, 4)
    }

    private suspend fun assertOrderCount(
        client: HttpClient,
        count: Long,
    ) {
        val orders = client.get("$URL/search") { authenticateAs(TestUser.CUSTOMER) }
        assertEquals(count, orders.body<PaginatedOrderResponseDTO>().totalCount)
    }

    private suspend fun HttpClient.create(
        request: OrderRequestDTO,
        user: TestUser = TestUser.CUSTOMER,
    ): HttpResponse =
        post(URL) {
            authenticateAs(user)
            jsonBody(request)
        }

    private suspend fun HttpClient.getDetail(id: String): OrderDetailResponseDTO =
        get("$URL/$id") { authenticateAs(TestUser.CUSTOMER) }.body()

    private companion object {
        const val URL = "/api/orders"
    }
}
