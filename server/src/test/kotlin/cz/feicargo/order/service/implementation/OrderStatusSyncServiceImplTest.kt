package cz.feicargo.order.service.implementation

import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.service.OrderStatusSyncResult
import cz.feicargo.station.entity.Station
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryOrderRepository
import cz.feicargo.util.InMemoryStationRepository
import cz.feicargo.util.InMemoryTrainSetRepository
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.RecordingEmailNotificationService
import cz.feicargo.util.RecordingEmailNotificationService.Type
import cz.feicargo.util.SampleStation
import cz.feicargo.util.SampleUser
import cz.feicargo.util.daysFromNow
import cz.feicargo.util.sampleOrder
import cz.feicargo.util.sampleTrainSet
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class OrderStatusSyncServiceImplTest {
    private val waitingTrain = sampleTrainSet(departureDate = daysFromNow(1), arrivalDate = daysFromNow(2))
    private val runningTrain = sampleTrainSet(departureDate = daysFromNow(-1), arrivalDate = daysFromNow(1))
    private val arrivedTrain = sampleTrainSet(departureDate = daysFromNow(-2), arrivalDate = daysFromNow(-1))

    @Test
    fun `do nothing when there are no orders to sync`() =
        runBlocking<Unit> {
            val queued = sampleOrder()
            val context = TestContext(queued)

            assertEquals(OrderStatusSyncResult(0, 0), context.sync())
            assertEquals(listOf(queued), context.orders.all)
            assertTrue(context.emails.sent.isEmpty())
        }

    @Test
    fun `move confirmed order to transit after departure`() =
        runBlocking<Unit> {
            val order = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = runningTrain.id.value)
            val context = TestContext(order)

            assertEquals(OrderStatusSyncResult(movedToInTransitCount = 1, movedToDeliveredCount = 0), context.sync())
            assertEquals(OrderStatus.IN_TRANSIT, context.orders.current(order).status)
            context.emails.sent.single().also { email ->
                assertEquals(Type.IN_TRANSIT, email.type)
                assertEquals(SampleUser.HARRY, email.user)
                assertEquals(order.id, email.order.id)
                assertEquals(runningTrain, email.trainSet)
                assertEquals("Praha", email.stationFromName)
                assertEquals("Ostrava", email.stationToName)
            }
        }

    @Test
    fun `move order in transit to delivered after arrival`() =
        runBlocking<Unit> {
            val order = sampleOrder(status = OrderStatus.IN_TRANSIT, trainSetId = arrivedTrain.id.value)
            val context = TestContext(order)

            assertEquals(OrderStatusSyncResult(movedToInTransitCount = 0, movedToDeliveredCount = 1), context.sync())
            assertEquals(OrderStatus.DELIVERED, context.orders.current(order).status)
            context.emails.sent.single().also { email ->
                assertEquals(Type.DELIVERED, email.type)
                assertEquals(order.id, email.order.id)
                assertEquals(arrivedTrain, email.trainSet)
            }
        }

    @Test
    fun `keep orders whose train has not departed or arrived yet`() =
        runBlocking<Unit> {
            val confirmed = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = waitingTrain.id.value)
            val inTransit = sampleOrder(status = OrderStatus.IN_TRANSIT, trainSetId = runningTrain.id.value)
            val context = TestContext(confirmed, inTransit)

            assertEquals(OrderStatusSyncResult(0, 0), context.sync())
            assertEquals(listOf(confirmed, inTransit), context.orders.all)
            assertTrue(context.emails.sent.isEmpty())
        }

    /** Server delší dobu neběžel, vlak mezitím vyjel i dorazil. */
    @Test
    fun `move confirmed order through both statuses and send only email about delivery`() =
        runBlocking<Unit> {
            val order = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = arrivedTrain.id.value)
            val context = TestContext(order)

            assertEquals(OrderStatusSyncResult(movedToInTransitCount = 1, movedToDeliveredCount = 1), context.sync())
            assertEquals(OrderStatus.DELIVERED, context.orders.current(order).status)
            context.orders.statusHistory.also { history ->
                assertEquals(listOf(OrderStatus.IN_TRANSIT, OrderStatus.DELIVERED), history.map { it.status })
                // Historie se řadí podle času, stavy proto nesmí mít stejný
                assertTrue(history[0].changedAt.isBefore(history[1].changedAt))
            }
            assertEquals(listOf(Type.DELIVERED), context.emails.sent.map { it.type })
        }

    @Test
    fun `sync orders of different trains independently`() =
        runBlocking<Unit> {
            val departed = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = runningTrain.id.value)
            val delivered =
                sampleOrder(user = SampleUser.RON, status = OrderStatus.IN_TRANSIT, trainSetId = arrivedTrain.id.value)
            val waiting = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = waitingTrain.id.value)
            val context = TestContext(departed, delivered, waiting)

            assertEquals(OrderStatusSyncResult(movedToInTransitCount = 1, movedToDeliveredCount = 1), context.sync())
            assertEquals(
                listOf(OrderStatus.IN_TRANSIT, OrderStatus.DELIVERED, OrderStatus.CONFIRMED),
                context.orders.all.map { it.status },
            )
            assertEquals(
                setOf(SampleUser.HARRY to Type.IN_TRANSIT, SampleUser.RON to Type.DELIVERED),
                context.emails.sent
                    .map { it.user to it.type }
                    .toSet(),
            )
        }

    @Test
    fun `lock orders before changing their status`() =
        runBlocking<Unit> {
            val confirmed = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = runningTrain.id.value)
            val inTransit = sampleOrder(status = OrderStatus.IN_TRANSIT, trainSetId = arrivedTrain.id.value)
            val context = TestContext(confirmed, inTransit)

            context.sync()

            assertEquals(setOf(confirmed.id.value, inTransit.id.value), context.orders.lockedIds)
        }

    @Test
    fun `skip orders without known train`() =
        runBlocking<Unit> {
            val withoutTrain = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = null)
            val withUnknownTrain = sampleOrder(status = OrderStatus.IN_TRANSIT, trainSetId = Uuid.random())
            val context = TestContext(withoutTrain, withUnknownTrain)

            assertEquals(OrderStatusSyncResult(0, 0), context.sync())
            assertEquals(listOf(withoutTrain, withUnknownTrain), context.orders.all)
        }

    @Test
    fun `use stations of train when order has no route`() =
        runBlocking<Unit> {
            val order = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = runningTrain.id.value).copy(route = null)
            val context = TestContext(order)

            context.sync()

            context.emails.sent.single().also { email ->
                assertEquals("Praha", email.stationFromName)
                assertEquals("Ostrava", email.stationToName)
            }
        }

    @Test
    fun `use ID of unknown station instead of its name`() =
        runBlocking<Unit> {
            val order = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = runningTrain.id.value)
            val context = TestContext(order, stations = listOf(SampleStation.PRAHA))

            context.sync()

            assertEquals(
                SampleStation.OSTRAVA.id.value
                    .toString(),
                context.emails.sent
                    .single()
                    .stationToName,
            )
        }

    @Test
    fun `change status without email when user is unknown`() =
        runBlocking<Unit> {
            val order = sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = runningTrain.id.value)
            val context = TestContext(order, users = emptyArray())

            assertEquals(1, context.sync().movedToInTransitCount)
            assertEquals(OrderStatus.IN_TRANSIT, context.orders.current(order).status)
            assertTrue(context.emails.sent.isEmpty())
        }

    @Test
    fun `send no emails when transaction fails`() =
        runBlocking<Unit> {
            val context = TestContext(sampleOrder(status = OrderStatus.CONFIRMED, trainSetId = runningTrain.id.value))
            context.transactions.commitFailure = IllegalStateException("Connection lost")

            assertFailsWith<IllegalStateException> { context.sync() }
            assertTrue(context.emails.sent.isEmpty())
        }

    private inner class TestContext(
        vararg orders: Order,
        users: Array<User> = arrayOf(SampleUser.HARRY, SampleUser.RON),
        stations: List<Station> = SampleStation.ALL,
        trainSets: Array<TrainSet> = arrayOf(waitingTrain, runningTrain, arrivedTrain),
    ) {
        val transactions = FakeTransactionManager()
        val orders = InMemoryOrderRepository(transactions, *orders)
        val emails = RecordingEmailNotificationService(transactions)

        private val service =
            OrderStatusSyncServiceImpl(
                orderRepository = this.orders,
                trainSetRepository = InMemoryTrainSetRepository(transactions, *trainSets),
                userRepository = InMemoryUserRepository(transactions, *users),
                stationRepository = InMemoryStationRepository(transactions, stations),
                emailNotificationService = emails,
                transactionManager = transactions,
            )

        suspend fun sync() = service.syncOrderStatuses()
    }
}
