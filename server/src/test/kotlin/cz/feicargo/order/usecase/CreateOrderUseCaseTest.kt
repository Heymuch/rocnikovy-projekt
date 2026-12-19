package cz.feicargo.order.usecase

import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.station.entity.Station
import cz.feicargo.user.entity.User
import cz.feicargo.util.FakeOrderCalculationService
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryOrderRepository
import cz.feicargo.util.InMemoryStationRepository
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.RecordingEmailNotificationService
import cz.feicargo.util.RecordingEmailNotificationService.Type
import cz.feicargo.util.SampleStation
import cz.feicargo.util.SampleUser
import cz.feicargo.util.sampleCalculation
import cz.feicargo.util.sampleOrderInput
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CreateOrderUseCaseTest {
    private val transactions = FakeTransactionManager()
    private val orders = InMemoryOrderRepository(transactions)
    private val calculations = FakeOrderCalculationService(transactions)
    private val emails = RecordingEmailNotificationService(transactions)

    @Test
    fun `store calculated order in queue`() =
        runBlocking<Unit> {
            val input = sampleOrderInput(name = "  Uhlí ")
            val calculation = sampleCalculation()

            val result = create(input)

            assertEquals(calculation.routeLengthKm, result.routeLengthKm)
            assertEquals(listOf(result.order), orders.all)
            result.order.also { order ->
                assertEquals(SampleUser.HARRY.id.value, order.userId)
                assertEquals("Uhlí", order.name)
                assertEquals(OrderStatus.IN_QUEUE, order.status)
                assertEquals(
                    "ORD-${order.id.value.toString().take(8).uppercase()}",
                    order.code,
                )
                assertEquals(calculation.totalPrice, order.totalPrice)
                assertEquals(calculation.maxLocomotivePrice, order.locomotivePrice)
                assertEquals(input.preferredDeparture, order.preferredDeparture)
                assertEquals(input.preferredArrival, order.preferredArrival)
                assertNull(order.trainSetId)
            }
            assertNotNull(result.order.route).also { route ->
                assertEquals(result.order.id.value, route.orderId)
                assertEquals(SampleStation.BRNO.id, route.stationFrom)
                assertEquals(SampleStation.OSTRAVA.id, route.stationTo)
                assertEquals(calculation.routeNodes, route.route)
            }
            assertNotNull(result.order.cargo).also { cargo ->
                assertEquals(result.order.id.value, cargo.orderId)
                assertEquals(calculation.cargoType.id.value, cargo.cargoTypeId)
                assertEquals(input.volume, cargo.volume)
                assertEquals(input.weight, cargo.weight)
                assertEquals(calculation.wagon.id.value, cargo.wagonId)
                assertEquals(calculation.wagonCount, cargo.wagonCount)
            }
        }

    @Test
    fun `notify customer about created order`() =
        runBlocking<Unit> {
            val order = create().order

            assertEquals(
                listOf(
                    RecordingEmailNotificationService.Notification(
                        type = Type.CREATED,
                        user = SampleUser.HARRY,
                        order = order,
                        stationFromName = "Brno",
                        stationToName = "Ostrava",
                        routeLengthKm = 170.0,
                    ),
                ),
                emails.sent,
            )
        }

    @Test
    fun `use ID of unknown station instead of its name`() =
        runBlocking<Unit> {
            create(stations = listOf(SampleStation.OSTRAVA))

            assertEquals(
                SampleStation.BRNO.id.value
                    .toString(),
                emails.sent.single().stationFromName,
            )
        }

    @Test
    fun `create order without email when user is unknown`() =
        runBlocking<Unit> {
            create(users = emptyArray())

            assertEquals(1, orders.all.size)
            assertTrue(emails.sent.isEmpty())
        }

    @Test
    fun `reject invalid input before slow calculation`() =
        runBlocking<Unit> {
            assertFailsWith<IllegalArgumentException> { create(sampleOrderInput(name = " ")) }

            assertEquals(0, calculations.callCount)
            assertTrue(orders.all.isEmpty())
        }

    @Test
    fun `send no email when transaction fails`() =
        runBlocking<Unit> {
            transactions.commitFailure = IllegalStateException("Connection lost")

            assertFailsWith<IllegalStateException> { create() }
            assertTrue(emails.sent.isEmpty())
        }

    private suspend fun create(
        input: OrderInput = sampleOrderInput(),
        users: Array<User> = arrayOf(SampleUser.HARRY),
        stations: List<Station> = SampleStation.ALL,
    ) = CreateOrderUseCase(
        orderRepository = orders,
        orderCalculationService = calculations,
        userRepository = InMemoryUserRepository(transactions, *users),
        stationRepository = InMemoryStationRepository(transactions, stations),
        emailNotificationService = emails,
        transactionManager = transactions,
    )(CreateOrderUseCase.Context(SampleUser.HARRY.id.value, input))
}
