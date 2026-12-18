package cz.feicargo.order.persistence.exposed

import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderCargo
import cz.feicargo.order.entity.OrderRoute
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.order.persistence.UserOrderStats
import cz.feicargo.station.entity.Station
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.exposed.TrainSetExposedRepository
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.exposed.UserExposedRepository
import cz.feicargo.util.ExposedRepositoryTest
import kotlinx.coroutines.flow.toList
import org.jetbrains.exposed.v1.core.statements.StatementType
import org.jetbrains.exposed.v1.r2dbc.R2dbcTransaction
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class OrderExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: OrderRepository = OrderExposedRepository()

    @Test
    fun `find order with route and cargo by ID`() =
        repositoryTest {
            val order = assertNotNull(repository.findById(DELIVERED_ORDER.id.value))
            val route = assertNotNull(order.route)

            // Uzly trasy počítá migrace, proto se kontrolují jen její konce
            assertEquals(PRAHA, route.route.first())
            assertEquals(OSTRAVA, route.route.last())
            assertEquals(DELIVERED_ORDER, order.copy(route = route.copy(route = emptyList())))
        }

    @Test
    fun `find no order by invalid ID`() =
        repositoryTest {
            assertNull(repository.findById(Uuid.NIL))
        }

    @Test
    fun `lock order only when found for update`() =
        repositoryTest {
            val order = repository.findById(DELIVERED_ORDER.id.value)
            assertFalse(hasRowLockOnOrders())

            assertEquals(order, repository.findById(DELIVERED_ORDER.id.value, forUpdate = true))
            assertTrue(hasRowLockOnOrders())
        }

    @Test
    fun `select orders by train set`() =
        repositoryTest {
            repository.selectByTrainSetId(SHARED_TRAIN_SET).also { result ->
                assertEquals(setOf(seedOrderId(2), seedOrderId(3)), result.map { it.id.value }.toSet())
                assertRelationsBelongToOrders(result)
            }
        }

    @Test
    fun `select no orders by unknown train set`() =
        repositoryTest {
            assertTrue(repository.selectByTrainSetId(Uuid.NIL).isEmpty())
        }

    @Test
    fun `find orders by status from earliest preferred departure`() =
        repositoryTest {
            repository.findByStatus(OrderStatus.IN_QUEUE).also { result ->
                assertEquals(listOf(seedOrderId(5), seedOrderId(6), seedOrderId(7)), result.map { it.id.value })
                assertRelationsBelongToOrders(result)
            }
        }

    @Test
    fun `find no orders by unused status`() =
        repositoryTest {
            assertTrue(repository.findByStatus(OrderStatus.EXPIRED).isEmpty())
        }

    @Test
    fun `lock orders only when found by status for update`() =
        repositoryTest {
            val orders = repository.findByStatus(OrderStatus.IN_QUEUE)
            assertFalse(hasRowLockOnOrders())

            assertEquals(orders, repository.findByStatus(OrderStatus.IN_QUEUE, forUpdate = true))
            assertTrue(hasRowLockOnOrders())
        }

    @Test
    fun `search orders of all users`() =
        repositoryTest {
            repository.search(page = 0, size = 100, userId = null).also { (items, totalCount) ->
                assertEquals(7, totalCount)
                assertEquals((1..7).map(::seedOrderId).toSet(), items.map { it.id.value }.toSet())
                assertRelationsBelongToOrders(items)
            }
        }

    @Test
    fun `search orders of given user`() =
        repositoryTest {
            repository.search(page = 0, size = 100, userId = RON).also { (items, totalCount) ->
                assertEquals(3, totalCount)
                assertEquals(setOf(3, 4, 7).map(::seedOrderId).toSet(), items.map { it.id.value }.toSet())
            }
        }

    @Test
    fun `search no orders of user without orders`() =
        repositoryTest {
            assertEquals(emptyList<Order>() to 0L, repository.search(page = 0, size = 100, userId = ALBUS))
        }

    @Test
    fun `search orders by pages`() =
        repositoryTest {
            val all = repository.search(page = 0, size = 100, userId = null).first

            assertEquals(all.take(4) to 7L, repository.search(page = 0, size = 4, userId = null))
            assertEquals(all.drop(4) to 7L, repository.search(page = 1, size = 4, userId = null))
            assertEquals(emptyList<Order>() to 7L, repository.search(page = 2, size = 4, userId = null))
        }

    @Test
    fun `search upcoming orders from nearest and then past ones from latest`() =
        repositoryTest {
            val userId = createUser()
            val pastOlder = repository.create(newOrder(userId, departure = "2000-01-01T08:00:00Z"))
            val upcomingLater = repository.create(newOrder(userId, departure = "2101-01-01T08:00:00Z"))
            val pastNewer = repository.create(newOrder(userId, departure = "2001-01-01T08:00:00Z"))
            val upcomingSooner = repository.create(newOrder(userId, departure = "2100-01-01T08:00:00Z"))

            repository.search(page = 0, size = 100, userId = userId).also { (items, totalCount) ->
                assertEquals(4, totalCount)
                assertEquals(listOf(upcomingSooner, upcomingLater, pastNewer, pastOlder), items)
            }
        }

    @Test
    fun `search orders by train set dates unless they are in queue`() =
        repositoryTest {
            val userId = createUser()
            val trainSetId = createTrainSet(departure = "2100-06-01T08:00:00Z")
            val sooner = repository.create(newOrder(userId, departure = "2100-01-01T08:00:00Z"))
            val later = repository.create(newOrder(userId, departure = "2101-01-01T08:00:00Z"))
            val confirmed =
                repository.create(
                    newOrder(userId, departure = "2000-01-01T08:00:00Z")
                        .copy(trainSetId = trainSetId, status = OrderStatus.CONFIRMED),
                )
            val queued =
                repository.create(
                    newOrder(userId, departure = "2000-01-01T08:00:00Z").copy(trainSetId = trainSetId),
                )

            assertEquals(
                listOf(sooner, confirmed, later, queued),
                repository.search(page = 0, size = 100, userId = userId).first,
            )
        }

    @Test
    fun `create order with route, cargo and initial status`() =
        repositoryTest {
            val order = newOrder()

            assertEquals(order, repository.create(order))
            assertEquals(order, repository.findById(order.id.value))
            assertEquals(listOf(OrderStatus.IN_QUEUE), statusHistory(order))
        }

    @Test
    fun `reject new order without route or cargo`() =
        repositoryTest {
            assertFailsWith<IllegalStateException> { repository.create(newOrder().copy(route = null)) }
            assertFailsWith<IllegalStateException> { repository.create(newOrder().copy(cargo = null)) }
        }

    @Test
    fun `update editable values of order`() =
        repositoryTest {
            val order = repository.create(newOrder())
            val other = repository.create(newOrder())
            val updated = order.withEditedValues()

            assertEquals(updated, repository.update(updated))

            assertEquals(updated, repository.findById(order.id.value))
            assertEquals(other, repository.findById(other.id.value))
            assertEquals(listOf(OrderStatus.IN_QUEUE), statusHistory(order))
        }

    @Test
    fun `keep values managed by transport when order is updated`() =
        repositoryTest {
            val order = repository.create(newOrder())

            repository.update(
                order.copy(
                    userId = RON,
                    trainSetId = SHARED_TRAIN_SET,
                    status = OrderStatus.CONFIRMED,
                    code = "TEST-CHANGED",
                    loadDate = Instant.parse("2100-01-01T06:00:00Z"),
                    unloadDate = Instant.parse("2100-01-01T20:00:00Z"),
                ),
            )

            assertEquals(order, repository.findById(order.id.value))
        }

    @Test
    fun `reject update of order without route or cargo`() =
        repositoryTest {
            val order = repository.create(newOrder())

            assertFailsWith<IllegalStateException> { repository.update(order.copy(route = null)) }
            assertFailsWith<IllegalStateException> { repository.update(order.copy(cargo = null)) }
        }

    @Test
    fun `select status history from oldest change`() =
        repositoryTest {
            repository.selectStatusHistoryByOrderId(DELIVERED_ORDER.id.value).also { result ->
                assertEquals(
                    listOf(
                        OrderStatus.IN_QUEUE to Instant.parse("2026-11-16T08:00:00Z"),
                        OrderStatus.CONFIRMED to Instant.parse("2026-11-18T13:20:00Z"),
                        OrderStatus.IN_TRANSIT to Instant.parse("2026-11-24T07:05:00Z"),
                        OrderStatus.DELIVERED to Instant.parse("2026-11-24T13:35:00Z"),
                    ),
                    result.map { it.status to it.changedAt },
                )
                assertTrue(result.all { it.orderId == DELIVERED_ORDER.id.value })
            }
        }

    @Test
    fun `select no status history by invalid order ID`() =
        repositoryTest {
            assertTrue(repository.selectStatusHistoryByOrderId(Uuid.NIL).isEmpty())
        }

    @Test
    fun `update status and add it to history`() =
        repositoryTest {
            val order = repository.create(newOrder())
            val changedAt = Instant.parse("2100-01-01T10:00:00Z")

            repository.updateStatus(order.id.value, OrderStatus.CANCELLED, changedAt)

            assertEquals(order.copy(status = OrderStatus.CANCELLED), repository.findById(order.id.value))
            repository.selectStatusHistoryByOrderId(order.id.value).also { result ->
                assertEquals(listOf(OrderStatus.IN_QUEUE, OrderStatus.CANCELLED), result.map { it.status })
                assertEquals(changedAt, result.last().changedAt)
            }
        }

    @Test
    fun `assign order to train set and add status to history`() =
        repositoryTest {
            val order = repository.create(newOrder())
            val assigned =
                order.copy(
                    trainSetId = SHARED_TRAIN_SET,
                    status = OrderStatus.CONFIRMED,
                    totalPrice = BigDecimal("9000.50"),
                    locomotivePrice = BigDecimal("4000.25"),
                    loadDate = Instant.parse("2100-01-01T06:00:00Z"),
                    unloadDate = Instant.parse("2100-01-01T20:00:00Z"),
                )

            repository.assignToTrainSet(
                orderId = order.id.value,
                trainSetId = SHARED_TRAIN_SET,
                status = OrderStatus.CONFIRMED,
                totalPrice = BigDecimal("9000.50"),
                locomotivePrice = BigDecimal("4000.25"),
                loadDate = Instant.parse("2100-01-01T06:00:00Z"),
                unloadDate = Instant.parse("2100-01-01T20:00:00Z"),
            )

            assertEquals(assigned, repository.findById(order.id.value))
            // Oba záznamy mají čas začátku transakce, jejich pořadí tu proto není dané
            assertEquals(setOf(OrderStatus.IN_QUEUE, OrderStatus.CONFIRMED), statusHistory(order).toSet())
        }

    @Test
    fun `select stats of users with orders`() =
        repositoryTest {
            assertEquals(
                mapOf(
                    HARRY to
                        UserOrderStats(
                            ordersCount = 4,
                            totalSpent = BigDecimal("180050.00"),
                            lastActivityAt = Instant.parse("2026-11-28T07:30:00Z"),
                        ),
                    RON to
                        UserOrderStats(
                            ordersCount = 3,
                            totalSpent = BigDecimal("119950.00"),
                            lastActivityAt = Instant.parse("2026-11-28T08:15:00Z"),
                        ),
                ),
                repository.selectUserStats(listOf(ALBUS, HARRY, RON)),
            )
        }

    @Test
    fun `leave expired and cancelled orders out of spent money`() =
        repositoryTest {
            val changedAt = Instant.parse("2100-01-01T10:00:00Z")
            repository.updateStatus(seedOrderId(4), OrderStatus.EXPIRED, changedAt)
            repository.updateStatus(seedOrderId(7), OrderStatus.CANCELLED, changedAt)

            repository.selectUserStats(listOf(RON)).getValue(RON).also { stats ->
                assertEquals(3, stats.ordersCount)
                assertEquals(BigDecimal("26900.00"), stats.totalSpent)
                // Za aktivitu zákazníka se počítá jen vytvoření objednávky
                assertEquals(Instant.parse("2026-11-28T08:15:00Z"), stats.lastActivityAt)
            }
        }

    @Test
    fun `select no stats without users or orders`() =
        repositoryTest {
            assertTrue(repository.selectUserStats(emptyList()).isEmpty())
            assertTrue(repository.selectUserStats(listOf(ALBUS)).isEmpty())
        }

    private suspend fun statusHistory(order: Order) = repository.selectStatusHistoryByOrderId(order.id.value).map { it.status }

    private fun assertRelationsBelongToOrders(orders: List<Order>) =
        orders.forEach { order ->
            assertEquals(order.id.value, order.route?.orderId)
            assertEquals(order.id.value, order.cargo?.orderId)
        }

    /** `SELECT … FOR UPDATE` si na rozdíl od běžného čtení bere na tabulku zámek `RowShareLock`. */
    private suspend fun R2dbcTransaction.hasRowLockOnOrders(): Boolean =
        exec(
            stmt =
                """
                select "mode" from "pg_locks"
                where "pid" = pg_backend_pid() and "relation" = 'orders'::regclass and "mode" = 'RowShareLock'
                """.trimIndent(),
            explicitStatementType = StatementType.SELECT,
        ) { row -> row.get("mode", String::class.java) }
            ?.toList()
            .orEmpty()
            .isNotEmpty()

    private suspend fun createUser(): Uuid {
        val id = Uuid.random()
        UserExposedRepository().upsert(
            User(User.Id(id), User.Email("$id@example.com"), User.Name("$id"), isBlocked = false),
        )
        return id
    }

    private suspend fun createTrainSet(departure: String): Uuid {
        val id = Uuid.random()
        val departureDate = Instant.parse(departure)
        TrainSetExposedRepository().create(
            TrainSet(
                id = TrainSet.Id(id),
                code = "TEST-$id",
                locomotiveId = 1,
                stationFrom = PRAHA,
                stationTo = OSTRAVA,
                departureDate = departureDate,
                arrivalDate = departureDate.plusSeconds(3600),
                expirationDate = departureDate.plusSeconds(7200),
            ),
        )
        return id
    }

    private fun newOrder(
        userId: Uuid = HARRY,
        departure: String = "2100-01-01T08:00:00Z",
    ): Order {
        val id = Uuid.random()
        val preferredDeparture = Instant.parse(departure)

        return Order(
            id = Order.Id(id),
            userId = userId,
            trainSetId = null,
            name = "Testovací objednávka",
            status = OrderStatus.IN_QUEUE,
            code = "TEST-$id",
            totalPrice = BigDecimal("1234.56"),
            locomotivePrice = BigDecimal("234.50"),
            loadDate = null,
            unloadDate = null,
            preferredDeparture = preferredDeparture,
            preferredArrival = preferredDeparture.plusSeconds(3600),
            route =
                OrderRoute(
                    id = OrderRoute.Id(Uuid.random()),
                    orderId = id,
                    stationFrom = Station.Id(PRAHA),
                    stationTo = Station.Id(OSTRAVA),
                    route = listOf(PRAHA, BRNO, OSTRAVA),
                ),
            cargo =
                OrderCargo(
                    id = OrderCargo.Id(Uuid.random()),
                    orderId = id,
                    cargoTypeId = 1,
                    volume = 70.5,
                    weight = 45.5,
                    wagonId = 1,
                    wagonCount = 1,
                ),
        )
    }

    private fun Order.withEditedValues() =
        copy(
            name = "Upravená objednávka",
            totalPrice = BigDecimal("6543.21"),
            locomotivePrice = BigDecimal("543.20"),
            preferredDeparture = Instant.parse("2100-02-01T08:00:00Z"),
            preferredArrival = Instant.parse("2100-02-01T18:00:00Z"),
            route =
                route?.copy(
                    stationFrom = Station.Id(OSTRAVA),
                    stationTo = Station.Id(BRNO),
                    route = listOf(OSTRAVA, BRNO),
                ),
            cargo =
                cargo?.copy(
                    cargoTypeId = 2,
                    volume = 130.0,
                    weight = 95.0,
                    wagonId = 2,
                    wagonCount = 2,
                ),
        )

    // Data z migrace V01_00_80__insert_complex_test_data.sql
    private companion object {
        val ALBUS = Uuid.parse("a1b05d0e-0000-4000-8000-000000000001")
        val HARRY = Uuid.parse("a1b05d0e-0000-4000-8000-000000000002")
        val RON = Uuid.parse("a1b05d0e-0000-4000-8000-000000000003")

        val PRAHA = Uuid.parse("71c9cdbf-ed69-5dbe-bc45-4f678ca1242c")
        val BRNO = Uuid.parse("d4783576-b7ae-5d6b-8cb5-19c5dc8f837e")
        val OSTRAVA = Uuid.parse("82cf53b9-05f5-5e78-b6d2-657c1931558f")

        // Souprava, kterou sdílí objednávky 2 a 3
        val SHARED_TRAIN_SET = Uuid.parse("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb2")

        fun seedOrderId(number: Int) = Uuid.parse("cccccccc-cccc-cccc-cccc-ccccccccccc$number")

        val DELIVERED_ORDER =
            Order(
                id = Order.Id(seedOrderId(1)),
                userId = HARRY,
                trainSetId = Uuid.parse("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb1"),
                name = "Dřevo Praha – Ostrava",
                status = OrderStatus.DELIVERED,
                code = "ORD-2026-001",
                totalPrice = BigDecimal("62450.00"),
                locomotivePrice = BigDecimal("21500.00"),
                loadDate = Instant.parse("2026-11-23T13:00:00Z"),
                unloadDate = Instant.parse("2026-11-24T15:00:00Z"),
                preferredDeparture = Instant.parse("2026-11-24T06:00:00Z"),
                preferredArrival = Instant.parse("2026-11-24T17:00:00Z"),
                route =
                    OrderRoute(
                        id = OrderRoute.Id(Uuid.parse("dddddddd-dddd-dddd-dddd-ddddddddddd1")),
                        orderId = seedOrderId(1),
                        stationFrom = Station.Id(PRAHA),
                        stationTo = Station.Id(OSTRAVA),
                    ),
                cargo =
                    OrderCargo(
                        id = OrderCargo.Id(Uuid.parse("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeee1")),
                        orderId = seedOrderId(1),
                        cargoTypeId = 1,
                        volume = 210.0,
                        weight = 120.0,
                        wagonId = 1,
                        wagonCount = 3,
                    ),
            )
    }
}
