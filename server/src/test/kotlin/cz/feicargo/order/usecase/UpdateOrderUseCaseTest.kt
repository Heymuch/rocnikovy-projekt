package cz.feicargo.order.usecase

import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.usecase.UpdateOrderUseCase.Result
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
import cz.feicargo.util.daysFromNow
import cz.feicargo.util.sampleCalculation
import cz.feicargo.util.sampleOrder
import cz.feicargo.util.sampleOrderInput
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class UpdateOrderUseCaseTest {
    private val transactions = FakeTransactionManager()
    private val original = sampleOrder()
    private val orders = InMemoryOrderRepository(transactions, original)
    private val calculations = FakeOrderCalculationService(transactions)
    private val emails = RecordingEmailNotificationService(transactions)

    @Test
    fun `recalculate order and keep its identity`() =
        runBlocking<Unit> {
            val input = sampleOrderInput(name = " Dřevo ")
            val calculation = sampleCalculation()
            val expected =
                original.copy(
                    name = "Dřevo",
                    totalPrice = calculation.totalPrice,
                    locomotivePrice = calculation.maxLocomotivePrice,
                    preferredDeparture = input.preferredDeparture,
                    preferredArrival = input.preferredArrival,
                    route =
                        original.route?.copy(
                            stationFrom = SampleStation.BRNO.id,
                            stationTo = SampleStation.OSTRAVA.id,
                            route = calculation.routeNodes,
                        ),
                    cargo =
                        original.cargo?.copy(
                            cargoTypeId = calculation.cargoType.id.value,
                            volume = input.volume,
                            weight = input.weight,
                            wagonId = calculation.wagon.id.value,
                            wagonCount = calculation.wagonCount,
                        ),
                )

            assertEquals(Result.Success(expected, calculation.routeLengthKm), update(input))
            assertEquals(expected, orders.current(original))
            assertEquals(setOf(original.id.value), orders.lockedIds)
        }

    @Test
    fun `notify owner about update made by admin`() =
        runBlocking<Unit> {
            update(userId = Uuid.random(), isAdmin = true)

            emails.sent.single().also { email ->
                assertEquals(Type.UPDATED, email.type)
                assertEquals(SampleUser.HARRY, email.user)
                assertEquals("Brno", email.stationFromName)
                assertEquals("Ostrava", email.stationToName)
                assertEquals(170.0, email.routeLengthKm)
            }
        }

    @Test
    fun `update order without email when user is unknown`() =
        runBlocking<Unit> {
            assertTrue(update(users = emptyArray()) is Result.Success)
            assertTrue(emails.sent.isEmpty())
        }

    @Test
    fun `reject update before slow calculation`() =
        runBlocking<Unit> {
            assertEquals(Result.NotFound, update(orderId = Uuid.random()))
            assertEquals(Result.Forbidden, update(userId = SampleUser.RON.id.value))

            orders.put(original.copy(status = OrderStatus.CONFIRMED))
            assertEquals(Result.InvalidStatus(OrderStatus.CONFIRMED), update())
            // Cizímu zákazníkovi se stav objednávky neprozradí
            assertEquals(Result.Forbidden, update(userId = SampleUser.RON.id.value))

            assertEquals(0, calculations.callCount)
            assertTrue(emails.sent.isEmpty())
        }

    @Test
    fun `reject invalid input before slow calculation`() =
        runBlocking<Unit> {
            assertFailsWith<IllegalArgumentException> { update(sampleOrderInput(name = " ")) }

            assertEquals(0, calculations.callCount)
            assertEquals(original, orders.current(original))
        }

    @Test
    fun `allow to keep original departure which is too close for new order`() =
        runBlocking<Unit> {
            val departure = daysFromNow(2)
            orders.put(original.copy(preferredDeparture = departure))

            val result = update(sampleOrderInput(preferredDeparture = departure, preferredArrival = daysFromNow(10)))

            assertTrue(result is Result.Success)
        }

    @Test
    fun `reject order which was assembled into train during calculation`() =
        runBlocking<Unit> {
            val confirmed = original.copy(status = OrderStatus.CONFIRMED, trainSetId = Uuid.random())
            calculations.duringCalculation = { orders.put(confirmed) }

            assertEquals(Result.InvalidStatus(OrderStatus.CONFIRMED), update())
            assertEquals(1, calculations.callCount)
            assertEquals(confirmed, orders.current(original))
            assertTrue(emails.sent.isEmpty())
        }

    @Test
    fun `return not found for order which disappeared during calculation`() =
        runBlocking<Unit> {
            calculations.duringCalculation = { orders.remove(original) }

            assertEquals(Result.NotFound, update())
            assertTrue(orders.all.isEmpty())
            assertTrue(emails.sent.isEmpty())
        }

    @Test
    fun `send no email when transaction fails`() =
        runBlocking<Unit> {
            // První transakce jen čte, selhat má až uložení
            calculations.duringCalculation = { transactions.commitFailure = IllegalStateException("Connection lost") }

            assertFailsWith<IllegalStateException> { update() }
            assertTrue(emails.sent.isEmpty())
        }

    private suspend fun update(
        input: OrderInput = sampleOrderInput(),
        orderId: Uuid = original.id.value,
        userId: Uuid = SampleUser.HARRY.id.value,
        isAdmin: Boolean = false,
        users: Array<User> = arrayOf(SampleUser.HARRY, SampleUser.RON),
    ) = UpdateOrderUseCase(
        orderRepository = orders,
        orderCalculationService = calculations,
        userRepository = InMemoryUserRepository(transactions, *users),
        stationRepository = InMemoryStationRepository(transactions),
        emailNotificationService = emails,
        transactionManager = transactions,
    )(UpdateOrderUseCase.Context(orderId, userId, isAdmin, input))
}
