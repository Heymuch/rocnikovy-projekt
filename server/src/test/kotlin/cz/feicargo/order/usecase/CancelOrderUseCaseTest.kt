package cz.feicargo.order.usecase

import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.usecase.CancelOrderUseCase.Result
import cz.feicargo.station.entity.Station
import cz.feicargo.user.entity.User
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryOrderRepository
import cz.feicargo.util.InMemoryStationRepository
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.RecordingEmailNotificationService
import cz.feicargo.util.RecordingEmailNotificationService.Type
import cz.feicargo.util.SampleStation
import cz.feicargo.util.SampleUser
import cz.feicargo.util.sampleOrder
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class CancelOrderUseCaseTest {
    private val transactions = FakeTransactionManager()
    private val original = sampleOrder()
    private val orders = InMemoryOrderRepository(transactions, original)
    private val emails = RecordingEmailNotificationService(transactions)

    @Test
    fun `cancel own order and notify customer`() =
        runBlocking<Unit> {
            val cancelled = original.copy(status = OrderStatus.CANCELLED)

            assertEquals(Result.Success(cancelled), cancel())
            assertEquals(cancelled, orders.current(original))
            assertEquals(listOf(OrderStatus.CANCELLED), orders.statusHistory.map { it.status })
            assertEquals(setOf(original.id.value), orders.lockedIds)
            assertEquals(
                listOf(
                    RecordingEmailNotificationService.Notification(
                        Type.CANCELLED,
                        SampleUser.HARRY,
                        cancelled,
                        "Praha",
                        "Ostrava",
                    ),
                ),
                emails.sent,
            )
        }

    @Test
    fun `notify owner about order cancelled by admin`() =
        runBlocking<Unit> {
            assertTrue(cancel(userId = Uuid.random(), isAdmin = true) is Result.Success)
            assertEquals(SampleUser.HARRY, emails.sent.single().user)
        }

    @Test
    fun `reject unknown order or order of another user`() =
        runBlocking<Unit> {
            assertEquals(Result.NotFound, cancel(orderId = Uuid.random()))
            assertEquals(Result.Forbidden, cancel(userId = SampleUser.RON.id.value))
            assertUnchanged(original)
        }

    @Test
    fun `reject order which is not in queue`() =
        runBlocking<Unit> {
            (OrderStatus.entries - OrderStatus.IN_QUEUE).forEach { status ->
                val order = original.copy(status = status)
                orders.put(order)

                assertEquals(Result.InvalidStatus(status), cancel(isAdmin = true))
                assertUnchanged(order)
            }
        }

    @Test
    fun `send email without stations when order has no route`() =
        runBlocking<Unit> {
            orders.put(original.copy(route = null))

            cancel()

            emails.sent.single().also { email ->
                assertNull(email.stationFromName)
                assertNull(email.stationToName)
            }
        }

    @Test
    fun `use ID of unknown station instead of its name`() =
        runBlocking<Unit> {
            cancel(stations = listOf(SampleStation.PRAHA))

            assertEquals(
                SampleStation.OSTRAVA.id.value
                    .toString(),
                emails.sent.single().stationToName,
            )
        }

    @Test
    fun `cancel order without email when user is unknown`() =
        runBlocking<Unit> {
            assertTrue(cancel(users = emptyArray()) is Result.Success)
            assertTrue(emails.sent.isEmpty())
        }

    @Test
    fun `send no email when transaction fails`() =
        runBlocking<Unit> {
            transactions.commitFailure = IllegalStateException("Connection lost")

            assertFailsWith<IllegalStateException> { cancel() }
            assertTrue(emails.sent.isEmpty())
        }

    private fun assertUnchanged(order: Order) {
        assertEquals(order, orders.current(order))
        assertTrue(orders.statusHistory.isEmpty())
        assertTrue(emails.sent.isEmpty())
    }

    private suspend fun cancel(
        orderId: Uuid = original.id.value,
        userId: Uuid = SampleUser.HARRY.id.value,
        isAdmin: Boolean = false,
        users: Array<User> = arrayOf(SampleUser.HARRY, SampleUser.RON),
        stations: List<Station> = SampleStation.ALL,
    ) = CancelOrderUseCase(
        orderRepository = orders,
        userRepository = InMemoryUserRepository(transactions, *users),
        stationRepository = InMemoryStationRepository(transactions, stations),
        emailNotificationService = emails,
        transactionManager = transactions,
    )(CancelOrderUseCase.Context(orderId, userId, isAdmin))
}
