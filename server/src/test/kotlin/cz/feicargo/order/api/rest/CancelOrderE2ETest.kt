package cz.feicargo.order.api.rest

import cz.feicargo.order.api.rest.dto.response.OrderDetailResponseDTO
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestEmailSender
import cz.feicargo.util.TestOrder
import cz.feicargo.util.TestUser
import cz.feicargo.util.UNKNOWN_ID
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class CancelOrderE2ETest : E2ETest() {
    @Test
    fun `cancel own order and keep it with history`() =
        e2eTest { client ->
            val original = client.getDetail(TestOrder.HARRY_IN_QUEUE)
            val response = client.cancel(TestOrder.HARRY_IN_QUEUE)

            assertEquals(HttpStatusCode.NoContent, response.status)
            client.getDetail(TestOrder.HARRY_IN_QUEUE).also { detail ->
                assertEquals(original.order.copy(status = OrderStatus.CANCELLED), detail.order)
                assertEquals(
                    listOf(OrderStatus.IN_QUEUE, OrderStatus.CANCELLED),
                    detail.statusHistory.map { it.status },
                )
            }
        }

    @Test
    fun `cancel order of customer by admin and notify customer`() =
        e2eTest { client ->
            val response = client.cancel(TestOrder.RON_IN_QUEUE, user = TestUser.ADMIN)

            assertEquals(HttpStatusCode.NoContent, response.status)
            assertEquals(OrderStatus.CANCELLED, client.getDetail(TestOrder.RON_IN_QUEUE).order.status)
            TestEmailSender.awaitEmail().also { email ->
                assertEquals(TestUser.OTHER_CUSTOMER.email, email.toEmail)
                assertContains(email.subject, "ORD-2026-007")
                assertContains(email.subject, "byla zrušena")
                assertContains(email.body, "Pardubice hlavní nádraží → Brno hlavní nádraží")
            }
        }

    @Test
    fun `reject repeated cancellation`() =
        e2eTest { client ->
            client.cancel(TestOrder.HARRY_IN_QUEUE)

            assertEquals(HttpStatusCode.Conflict, client.cancel(TestOrder.HARRY_IN_QUEUE).status)
            assertEquals(2, client.getDetail(TestOrder.HARRY_IN_QUEUE).statusHistory.size)
        }

    @Test
    fun `reject cancellation of order which is not in queue`() =
        e2eTest { client ->
            listOf(
                TestOrder.HARRY_DELIVERED to OrderStatus.DELIVERED,
                TestOrder.HARRY_IN_TRANSIT to OrderStatus.IN_TRANSIT,
                TestOrder.RON_CONFIRMED to OrderStatus.CONFIRMED,
            ).forEach { (id, status) ->
                assertEquals(HttpStatusCode.Conflict, client.cancel(id, user = TestUser.ADMIN).status)
                assertEquals(status, client.getDetail(id).order.status)
            }
        }

    @Test
    fun `reject customer cancelling order of another user`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Forbidden, client.cancel(TestOrder.RON_IN_QUEUE).status)
            assertEquals(OrderStatus.IN_QUEUE, client.getDetail(TestOrder.RON_IN_QUEUE).order.status)
        }

    @Test
    fun `return not found for unknown order`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.NotFound, client.cancel(UNKNOWN_ID).status)
        }

    @Test
    fun `reject invalid order ID`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.cancel("abc").status)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.post("$URL/${TestOrder.HARRY_IN_QUEUE}/cancel").status)
        }

    private suspend fun HttpClient.cancel(
        id: String,
        user: TestUser = TestUser.CUSTOMER,
    ): HttpResponse = post("$URL/$id/cancel") { authenticateAs(user) }

    private suspend fun HttpClient.getDetail(id: String): OrderDetailResponseDTO = get("$URL/$id") { authenticateAs(TestUser.ADMIN) }.body()

    private companion object {
        const val URL = "/api/orders"
    }
}
