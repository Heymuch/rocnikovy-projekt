package cz.feicargo.trainset.service.implementation

import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.station.entity.Station
import cz.feicargo.trainset.service.TrainAssemblyResult
import cz.feicargo.user.entity.User
import cz.feicargo.util.FakeRouteService
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryLocomotiveRepository
import cz.feicargo.util.InMemoryOrderRepository
import cz.feicargo.util.InMemoryStationRepository
import cz.feicargo.util.InMemoryTrainSetRepository
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.InMemoryWagonRepository
import cz.feicargo.util.RecordingEmailNotificationService
import cz.feicargo.util.RecordingEmailNotificationService.Type
import cz.feicargo.util.SampleLocomotive
import cz.feicargo.util.SampleStation
import cz.feicargo.util.SampleUser
import cz.feicargo.util.SampleWagon
import cz.feicargo.util.daysFromNow
import cz.feicargo.util.sampleOrder
import kotlinx.coroutines.runBlocking
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class TrainAssemblyServiceImplTest {
    /** Příklad z `project.md` (8.4). */
    @Test
    fun `join orders with common departure window into one train`() =
        runBlocking<Unit> {
            val day = daysFromNow(10)
            val a = order(900.0, departure = day.plusHours(8), arrival = day.plusDays(4).plusHours(8))
            val b = order(800.0, departure = day.plusDays(1).plusHours(6), arrival = day.plusDays(5).plusHours(12))
            val c =
                order(
                    700.0,
                    departure = day.plusDays(3).plusHours(10),
                    arrival = day.plusDays(6).plusHours(10),
                    user = SampleUser.RON,
                )
            val context = TestContext(a, b, c)

            val result = context.assemble()

            val trainSet = context.trainSets.all.single()
            assertEquals(TrainAssemblyResult(1, 3, listOf(trainSet.code)), result)
            assertContains(trainSet.code, Regex("^TRAIN-\\d{4}-[0-9A-F]{6}$"))
            assertEquals(SampleLocomotive.TRAXX.id.value, trainSet.locomotiveId)
            assertEquals(SampleStation.PRAHA.id.value, trainSet.stationFrom)
            assertEquals(SampleStation.OSTRAVA.id.value, trainSet.stationTo)

            // Odjezd na začátku společného okna, cesta trvá 6 h
            val departure = day.plusDays(3).plusHours(10)
            assertEquals(departure, trainSet.departureDate)
            assertEquals(departure.plusHours(6), trainSet.arrivalDate)
            assertEquals(departure.plusHours(12), trainSet.expirationDate)

            listOf(a, b, c).forEach { original ->
                assertEquals(
                    original.copy(
                        status = OrderStatus.CONFIRMED,
                        trainSetId = trainSet.id.value,
                        // Třetina z 38 000 Kč místo celých 48 000 Kč
                        locomotivePrice = BigDecimal("12666.67"),
                        totalPrice = BigDecimal("62760.67"),
                        loadDate = departure.plusHours(-6),
                        unloadDate = departure.plusHours(12),
                    ),
                    context.orders.current(original),
                )
            }
        }

    @Test
    fun `assemble nothing when queue is empty or there are no locomotives`() =
        runBlocking<Unit> {
            val confirmed = sampleOrder(status = OrderStatus.CONFIRMED)
            assertNothingAssembled(TestContext(confirmed))

            val queued = order(3000.0)
            assertNothingAssembled(TestContext(queued, locomotives = emptyList()))
        }

    @Test
    fun `dispatch train since seventy percent utilization`() =
        runBlocking<Unit> {
            // 70 % ze 3 200 t
            assertEquals(1, TestContext(order(2240.0)).assemble().createdTrainSetsCount)
            assertNothingAssembled(TestContext(order(2239.5)))
        }

    @Test
    fun `dispatch underutilized train when some order is urgent`() =
        runBlocking<Unit> {
            val urgent = order(900.0, departure = Instant.now().plusHours(71))
            assertEquals(1, TestContext(urgent).assemble().assignedOrdersCount)

            val notUrgent = order(900.0, departure = Instant.now().plusHours(73))
            assertNothingAssembled(TestContext(notUrgent))
        }

    @Test
    fun `take less urgent order along with urgent one`() =
        runBlocking<Unit> {
            val urgent = order(300.0, departure = daysFromNow(2), arrival = daysFromNow(8))
            val commonDeparture = daysFromNow(5)
            val other = order(300.0, departure = commonDeparture, arrival = daysFromNow(9))
            val context = TestContext(urgent, other)

            assertEquals(2, context.assemble().assignedOrdersCount)
            assertEquals(
                commonDeparture,
                context.trainSets.all
                    .single()
                    .departureDate,
            )
        }

    @Test
    fun `choose cheapest locomotive which can tow the train`() =
        runBlocking<Unit> {
            mapOf(
                1200.0 to SampleLocomotive.EFFISHUNTER,
                1200.5 to SampleLocomotive.ESO,
                2000.0 to SampleLocomotive.ESO,
                2500.0 to SampleLocomotive.TRAXX,
                3200.0 to SampleLocomotive.VECTRON,
            ).forEach { (grossWeight, locomotive) ->
                val context = TestContext(order(grossWeight, departure = daysFromNow(2)))

                context.assemble()

                assertEquals(
                    locomotive.id.value,
                    context.trainSets.all
                        .single()
                        .locomotiveId,
                    "$grossWeight t",
                )
            }
        }

    @Test
    fun `do not join orders with different routes`() =
        runBlocking<Unit> {
            val direct = listOf(SampleStation.PRAHA.id.value, SampleStation.OSTRAVA.id.value)
            val viaBrno = listOf(direct.first(), SampleStation.BRNO.id.value, direct.last())
            val orders = listOf(direct, viaBrno).map { order(1500.0).withRoute(it) }

            assertNothingAssembled(TestContext(*orders.toTypedArray()))
        }

    @Test
    fun `do not join orders without common departure window`() =
        runBlocking<Unit> {
            val first = order(1500.0, departure = daysFromNow(10), arrival = daysFromNow(14))
            val second = order(1500.0, departure = daysFromNow(14), arrival = daysFromNow(18))

            // Vlak musí nejpozději 14. den už dorazit, okna se tedy nepřekrývají
            assertNothingAssembled(TestContext(first, second))
        }

    @Test
    fun `skip order which exceeds remaining capacity and take lighter one`() =
        runBlocking<Unit> {
            val first = order(2000.0, departure = daysFromNow(10))
            val tooHeavy = order(1500.0, departure = daysFromNow(11))
            val lighter = order(1200.0, departure = daysFromNow(12))
            val context = TestContext(first, tooHeavy, lighter)

            assertEquals(2, context.assemble().assignedOrdersCount)
            assertEquals(
                listOf(OrderStatus.CONFIRMED, OrderStatus.IN_QUEUE, OrderStatus.CONFIRMED),
                context.orders.all.map { it.status },
            )
        }

    @Test
    fun `create more trains for one route`() =
        runBlocking<Unit> {
            val orders = List(3) { order(2500.0, departure = daysFromNow(10L + it)) }
            val context = TestContext(*orders.toTypedArray())

            val result = context.assemble()

            assertEquals(3, result.createdTrainSetsCount)
            assertEquals(context.trainSets.all.map { it.code }, result.createdTrainSetCodes)
            assertEquals(
                3,
                context.orders.all
                    .distinctBy { it.trainSetId }
                    .size,
            )
        }

    /** První objednávka zabrala druhou, ale vlak nenaplnila; druhá se třetí už ho naplní. */
    @Test
    fun `return orders of rejected train so that they can join another one`() =
        runBlocking<Unit> {
            val first = order(300.0, departure = daysFromNow(10), arrival = daysFromNow(13))
            val second = order(1200.0, departure = daysFromNow(11), arrival = daysFromNow(20))
            val third = order(1200.0, departure = daysFromNow(15), arrival = daysFromNow(21))
            val context = TestContext(first, second, third)

            assertEquals(2, context.assemble().assignedOrdersCount)
            assertEquals(first, context.orders.current(first))
            assertEquals(
                context.orders.current(second).trainSetId,
                context.orders.current(third).trainSetId,
            )
        }

    @Test
    fun `leave at least six hours for loading`() =
        runBlocking<Unit> {
            val context = TestContext(order(900.0, departure = daysFromNow(-1), arrival = daysFromNow(3)))
            val before = Instant.now()

            context.assemble()

            val departure =
                context.trainSets.all
                    .single()
                    .departureDate
            assertTrue(departure in before.plusHours(6)..Instant.now().plusHours(6))
        }

    @Test
    fun `round travel time up to minutes and to at least half an hour`() =
        runBlocking<Unit> {
            mapOf(0.5 to 30L, 30.0 to 30L, 100.5 to 101L, 360.0 to 360L).forEach { (lengthKm, minutes) ->
                val context = TestContext(order(2500.0), routeLengthKm = lengthKm)

                context.assemble()

                val trainSet = context.trainSets.all.single()
                assertEquals(
                    Duration.ofMinutes(minutes),
                    Duration.between(trainSet.departureDate, trainSet.arrivalDate),
                    "$lengthKm km",
                )
            }
        }

    @Test
    fun `expire order heavier than capacity of strongest locomotive`() =
        runBlocking<Unit> {
            assertExpired(order(3200.5), OrderExpirationReason.EXCEEDS_LOCOMOTIVE_CAPACITY)
        }

    @Test
    fun `expire order which can no longer arrive in time`() =
        runBlocking<Unit> {
            // 6 h na nakládku a 6 h na cestu
            val order = order(900.0, departure = daysFromNow(-3), arrival = Instant.now().plusHours(11))

            assertExpired(order, OrderExpirationReason.ARRIVAL_NO_LONGER_ACHIEVABLE)
        }

    @Test
    fun `assemble train from other orders when some order expires`() =
        runBlocking<Unit> {
            val expired = order(900.0, departure = daysFromNow(-5), arrival = daysFromNow(-1))
            val valid = order(2500.0)
            val context = TestContext(expired, valid)

            val result = context.assemble()

            assertEquals(1, result.assignedOrdersCount)
            assertEquals(1, result.unfulfillableOrdersCount)
            assertEquals(listOf(OrderStatus.EXPIRED, OrderStatus.CONFIRMED), context.orders.all.map { it.status })
        }

    @Test
    fun `leave orders without route, cargo or known wagon in queue`() =
        runBlocking<Unit> {
            val order = order(2500.0)

            assertNothingAssembled(
                TestContext(
                    order(2500.0).copy(route = null),
                    order(2500.0).withRoute(emptyList()),
                    order(2500.0).copy(cargo = null),
                    order.copy(cargo = order.cargo?.copy(wagonId = 99)),
                ),
            )
        }

    @Test
    fun `lock queued orders`() =
        runBlocking<Unit> {
            val order = order(900.0)
            val context = TestContext(order)

            context.assemble()

            assertEquals(setOf(order.id.value), context.orders.lockedIds)
        }

    @Test
    fun `notify customer about confirmed order`() =
        runBlocking<Unit> {
            val order = order(2500.0)
            val context = TestContext(order)

            context.assemble()

            val confirmed = context.orders.current(order)
            context.emails.sent.single().also { email ->
                assertEquals(Type.CONFIRMED, email.type)
                assertEquals(SampleUser.HARRY, email.user)
                assertEquals(order.id, email.order.id)
                assertEquals("Praha", email.stationFromName)
                assertEquals("Ostrava", email.stationToName)
                assertEquals(context.trainSets.all.single(), email.trainSet)
                assertEquals(confirmed.totalPrice, email.finalTotalPrice)
                assertEquals(confirmed.loadDate, email.loadDate)
                assertEquals(confirmed.unloadDate, email.unloadDate)
            }
        }

    @Test
    fun `use ID of unknown station instead of its name`() =
        runBlocking<Unit> {
            val context = TestContext(order(2500.0), stations = listOf(SampleStation.OSTRAVA))

            context.assemble()

            assertEquals(
                SampleStation.PRAHA.id.value
                    .toString(),
                context.emails.sent
                    .single()
                    .stationFromName,
            )
        }

    @Test
    fun `process orders of unknown users without emails`() =
        runBlocking<Unit> {
            val context = TestContext(order(2500.0), order(3200.5), users = emptyArray())

            val result = context.assemble()

            assertEquals(1, result.assignedOrdersCount)
            assertEquals(1, result.unfulfillableOrdersCount)
            assertTrue(context.emails.sent.isEmpty())
        }

    @Test
    fun `send no emails when transaction fails`() =
        runBlocking<Unit> {
            val context = TestContext(order(2500.0), order(3200.5))
            context.transactions.commitFailure = IllegalStateException("Connection lost")

            assertFailsWith<IllegalStateException> { context.assemble() }
            assertTrue(context.emails.sent.isEmpty())
        }

    private suspend fun assertNothingAssembled(context: TestContext) {
        val original = context.orders.all

        assertEquals(TrainAssemblyResult(0, 0, emptyList()), context.assemble())
        assertEquals(original, context.orders.all)
        assertTrue(context.trainSets.all.isEmpty())
        assertTrue(context.emails.sent.isEmpty())
    }

    private suspend fun assertExpired(
        order: Order,
        reason: OrderExpirationReason,
    ) {
        val context = TestContext(order)

        assertEquals(TrainAssemblyResult(0, 0, emptyList(), unfulfillableOrdersCount = 1), context.assemble())
        context.orders.current(order).also { expired ->
            assertEquals(OrderStatus.EXPIRED, expired.status)
            assertNull(expired.trainSetId)
        }
        assertTrue(context.trainSets.all.isEmpty())
        context.emails.sent.single().also { email ->
            assertEquals(Type.EXPIRED, email.type)
            assertEquals(reason, email.expirationReason)
            assertEquals("Praha", email.stationFromName)
            assertEquals("Ostrava", email.stationToName)
        }
    }

    /** Objednávka o dané hmotnosti včetně deseti vagónů Eaos. */
    private fun order(
        grossWeight: Double,
        departure: Instant = daysFromNow(10),
        arrival: Instant = departure.plusDays(4),
        user: User = SampleUser.HARRY,
    ) = sampleOrder(
        user = user,
        preferredDeparture = departure,
        preferredArrival = arrival,
        weight = grossWeight - 10 * SampleWagon.EAOS.tareWeight,
        wagonCount = 10,
    )

    private fun Order.withRoute(nodes: List<Uuid>) = copy(route = route?.copy(route = nodes))

    private fun Instant.plusHours(hours: Long) = plus(Duration.ofHours(hours))

    private fun Instant.plusDays(days: Long) = plus(Duration.ofDays(days))

    private class TestContext(
        vararg orders: Order,
        users: Array<User> = arrayOf(SampleUser.HARRY, SampleUser.RON),
        stations: List<Station> = SampleStation.ALL,
        locomotives: List<Locomotive> = SampleLocomotive.ALL,
        routeLengthKm: Double = 360.0,
    ) {
        val transactions = FakeTransactionManager()
        val orders = InMemoryOrderRepository(transactions, *orders)
        val trainSets = InMemoryTrainSetRepository(transactions)
        val emails = RecordingEmailNotificationService(transactions)

        private val service =
            TrainAssemblyServiceImpl(
                orderRepository = this.orders,
                trainSetRepository = trainSets,
                wagonRepository = InMemoryWagonRepository(transactions),
                locomotiveRepository = InMemoryLocomotiveRepository(transactions, locomotives),
                routeService = FakeRouteService(lengthKm = routeLengthKm),
                userRepository = InMemoryUserRepository(transactions, *users),
                stationRepository = InMemoryStationRepository(transactions, stations),
                emailNotificationService = emails,
                transactionManager = transactions,
            )

        suspend fun assemble() = service.assembleTrains()
    }
}
