package cz.feicargo.trainset.api.rest

import cz.feicargo.order.api.rest.dto.OrderDTO
import cz.feicargo.order.api.rest.dto.request.OrderRequestDTO
import cz.feicargo.order.api.rest.dto.response.OrderDetailResponseDTO
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.trainset.api.rest.dto.response.AssembleTrainSetsResponseDTO
import cz.feicargo.trainset.api.rest.dto.response.PaginatedTrainSetResponseDTO
import cz.feicargo.trainset.api.rest.dto.response.TrainSetDetailResponseDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestDatabase
import cz.feicargo.util.TestEmailSender
import cz.feicargo.util.TestOrder
import cz.feicargo.util.TestStation
import cz.feicargo.util.TestUser
import cz.feicargo.util.orderRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AssembleTrainSetsE2ETest : E2ETest() {
    @Test
    fun `assemble no train set when queue is empty`() =
        e2eTest { client ->
            clearQueue()

            val response = client.assemble()

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(NOTHING_ASSEMBLED, response.body<AssembleTrainSetsResponseDTO>())
        }

    @Test
    fun `assemble train set for order which utilizes locomotive`() =
        e2eTest { client ->
            clearQueue()
            val queued = client.createOrder(HEAVY_ORDER)

            val result = client.assemble().body<AssembleTrainSetsResponseDTO>()
            assertEquals(1, result.createdTrainSetsCount)
            assertEquals(1, result.assignedOrdersCount)

            val confirmed = client.getOrder(queued.id)
            val trainSet = client.getTrainSet(assertNotNull(confirmed.order.trainSetId))
            assertEquals(result.createdTrainSetCodes, listOf(trainSet.code))
            assertEquals(TestStation.PARDUBICE, trainSet.stationFromId)
            assertEquals(TestStation.PRELOUC, trainSet.stationToId)
            assertEquals(listOf(queued.id), trainSet.orders.map { it.order.id })
            assertEquals(42, trainSet.totalWagons)

            // 2 424 t utáhne nejlevněji TRAXX (38 000 Kč); ve frontě se počítalo s nejdražší lokomotivou (48 000 Kč)
            assertEquals(3, client.getLocomotiveId(trainSet.id))
            assertEquals(48000.0, queued.locomotivePrice)
            assertEquals(
                queued.copy(
                    trainSetId = trainSet.id,
                    status = OrderStatus.CONFIRMED,
                    totalPrice = queued.totalPrice - 10000,
                    locomotivePrice = 38000.0,
                    loadDate = trainSet.departureDate.plusHours(-6),
                    unloadDate = trainSet.arrivalDate.plusHours(6),
                ),
                confirmed.order,
            )
            assertEquals(queued.preferredDeparture, trainSet.departureDate)
            // Krátká trasa, uplatní se nejkratší doba jízdy
            assertEquals(MIN_TRAVEL_TIME, Duration.between(trainSet.departureDate.instant(), trainSet.arrivalDate.instant()))
            assertEquals(
                listOf(OrderStatus.IN_QUEUE, OrderStatus.CONFIRMED),
                confirmed.statusHistory.map { it.status },
            )
        }

    @Test
    fun `notify customer about confirmed order by email`() =
        e2eTest { client ->
            clearQueue()
            val order = client.createOrder(HEAVY_ORDER)
            assertContains(TestEmailSender.awaitEmail().subject, "byla přijata")

            val trainSetCode =
                client
                    .assemble()
                    .body<AssembleTrainSetsResponseDTO>()
                    .createdTrainSetCodes
                    .single()

            TestEmailSender.awaitEmail().also { email ->
                assertEquals(TestUser.CUSTOMER.email, email.toEmail)
                assertContains(email.subject, order.code)
                assertContains(email.subject, trainSetCode)
            }
        }

    @Test
    fun `join orders of different customers into one train set`() =
        e2eTest { client ->
            clearQueue()
            // Samostatně ani jedna objednávka lokomotivu nevytíží: 2 072 t a 288 t
            val first = client.createOrder(orderRequest(volume = 1500.0, weight = 1500.0))
            val second =
                client.createOrder(orderRequest(volume = 200.0, weight = 200.0), user = TestUser.OTHER_CUSTOMER)

            val result = client.assemble().body<AssembleTrainSetsResponseDTO>()
            assertEquals(1, result.createdTrainSetsCount)
            assertEquals(2, result.assignedOrdersCount)

            val orders = listOf(first, second).map { client.getOrder(it.id).order }
            val trainSet = client.getTrainSet(assertNotNull(orders.first().trainSetId))
            assertEquals(setOf(first.id, second.id), trainSet.orders.map { it.order.id }.toSet())
            // Pronájem lokomotivy (TRAXX, 38 000 Kč) se dělí rovným dílem
            orders.forEach { assertEquals(19000.0, it.locomotivePrice) }
        }

    @Test
    fun `leave order in queue when it does not utilize locomotive`() =
        e2eTest { client ->
            clearQueue()
            val order = client.createOrder(orderRequest())

            assertEquals(NOTHING_ASSEMBLED, client.assemble().body<AssembleTrainSetsResponseDTO>())
            assertEquals(order, client.getOrder(order.id).order)
        }

    @Test
    fun `assemble train set for urgent order regardless of utilization`() =
        e2eTest { client ->
            clearQueue()
            val order = client.createOrder(orderRequest())
            // Přes API lze zadat odjezd nejdříve za 7 dní
            TestDatabase.execute(
                """update "orders" set "preferred_departure" = now() + interval '2 days' where "id" = '${order.id}'""",
            )

            assertEquals(1, client.assemble().body<AssembleTrainSetsResponseDTO>().assignedOrdersCount)
            assertEquals(OrderStatus.CONFIRMED, client.getOrder(order.id).order.status)
        }

    @Test
    fun `expire order which can no longer arrive in time and notify customer`() =
        e2eTest { client ->
            clearQueue(exceptOrderId = TestOrder.HARRY_IN_QUEUE)
            TestDatabase.execute(
                """
                update "orders"
                set "preferred_departure" = now() - interval '2 days', "preferred_arrival" = now() - interval '1 day'
                where "id" = '${TestOrder.HARRY_IN_QUEUE}'
                """.trimIndent(),
            )

            assertEquals(NOTHING_ASSEMBLED, client.assemble().body<AssembleTrainSetsResponseDTO>())
            client.getOrder(TestOrder.HARRY_IN_QUEUE).also { detail ->
                assertEquals(OrderStatus.EXPIRED, detail.order.status)
                assertNull(detail.order.trainSetId)
                assertEquals(
                    listOf(OrderStatus.IN_QUEUE, OrderStatus.EXPIRED),
                    detail.statusHistory.map { it.status },
                )
            }
            TestEmailSender.awaitEmail().also { email ->
                assertEquals(TestUser.CUSTOMER.email, email.toEmail)
                assertContains(email.subject, "ORD-2026-005")
                assertContains(email.subject, "nebylo možné zařadit")
            }
        }

    @Test
    fun `reject customer`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Forbidden, client.assemble(user = TestUser.CUSTOMER).status)
            assertEquals(OrderStatus.IN_QUEUE, client.getOrder(TestOrder.HARRY_IN_QUEUE).order.status)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.post(URL).status)
        }

    /** Termíny objednávek z migrace jsou pevné, výsledek sestavení by s nimi závisel na aktuálním datu. */
    private fun clearQueue(exceptOrderId: String? = null) =
        TestDatabase.execute(
            """delete from "orders" where "status" = 'IN_QUEUE' and "id"::text <> '${exceptOrderId.orEmpty()}'""",
        )

    private fun String.instant() = Instant.parse(this)

    private fun String.plusHours(hours: Long) = instant().plus(Duration.ofHours(hours)).toString()

    private suspend fun HttpClient.assemble(user: TestUser = TestUser.ADMIN): HttpResponse = post(URL) { authenticateAs(user) }

    private suspend fun HttpClient.createOrder(
        request: OrderRequestDTO,
        user: TestUser = TestUser.CUSTOMER,
    ): OrderDTO =
        post("/api/orders") {
            authenticateAs(user)
            jsonBody(request)
        }.body<OrderDetailResponseDTO>().order

    private suspend fun HttpClient.getOrder(id: String): OrderDetailResponseDTO =
        get("/api/orders/$id") { authenticateAs(TestUser.ADMIN) }.body()

    private suspend fun HttpClient.getTrainSet(id: String): TrainSetDetailResponseDTO =
        get("/api/train-sets/$id") { authenticateAs(TestUser.ADMIN) }.body()

    // Detail soupravy ID lokomotivy neobsahuje
    private suspend fun HttpClient.getLocomotiveId(trainSetId: String): Long =
        get("/api/train-sets/search") { authenticateAs(TestUser.ADMIN) }
            .body<PaginatedTrainSetResponseDTO>()
            .items
            .single { it.id == trainSetId }
            .locomotiveId

    private companion object {
        const val URL = "/api/train-sets/assemble"

        val NOTHING_ASSEMBLED = AssembleTrainSetsResponseDTO(0, 0, emptyList())
        val MIN_TRAVEL_TIME: Duration = Duration.ofMinutes(30)

        /** 42 vagónů Eaos, celkem 2 424 t – přes 70 % kapacity nejsilnější lokomotivy (3 200 t). */
        val HEAVY_ORDER = orderRequest(volume = 3000.0, weight = 1500.0)
    }
}
