package cz.feicargo.util

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.cargotype.persistence.CargoTypeRepository
import cz.feicargo.commons.page.Page
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.entity.OrderStatusHistory
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.order.persistence.UserOrderStats
import cz.feicargo.route.entity.RailwayEdge
import cz.feicargo.route.entity.RailwayNode
import cz.feicargo.route.persistence.RailwayGraphRepository
import cz.feicargo.route.persistence.RailwayNodeRepository
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.TrainSetRepository
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import cz.feicargo.wagon.entity.Wagon
import cz.feicargo.wagon.persistence.WagonRepository
import java.math.BigDecimal
import java.time.Instant
import kotlin.uuid.Uuid

// Repozitáře pro jednotkové testy. Stejně jako ty skutečné vyžadují otevřenou transakci.

class InMemoryOrderRepository(
    private val transactions: FakeTransactionManager,
    vararg orders: Order,
) : OrderRepository {
    private val ordersById = orders.associateByTo(linkedMapOf()) { it.id.value }

    /** Změny stavů v pořadí, v jakém byly zapsány. */
    val statusHistory = mutableListOf<OrderStatusHistory>()

    /** Objednávky načtené se zámkem (`FOR UPDATE`). */
    val lockedIds = mutableSetOf<Uuid>()

    var stats = emptyMap<Uuid, UserOrderStats>()

    val all: List<Order> get() = ordersById.values.toList()

    /** Aktuální podoba objednávky (pro ověření v testu, nevyžaduje transakci). */
    fun current(order: Order): Order = ordersById.getValue(order.id.value)

    /** Vloží nebo přepíše objednávku mimo testovaný kód, např. jako souběžná změna. */
    fun put(order: Order) {
        ordersById[order.id.value] = order
    }

    fun remove(order: Order) {
        ordersById.remove(order.id.value)
    }

    override suspend fun search(
        page: Int,
        size: Int,
        userId: Uuid?,
    ): Pair<List<Order>, Long> {
        transactions.requireActive()
        val matching = all.filter { userId == null || it.userId == userId }
        return matching.drop(page * size).take(size) to matching.size.toLong()
    }

    override suspend fun selectByTrainSetId(trainSetId: Uuid): List<Order> {
        transactions.requireActive()
        return all.filter { it.trainSetId == trainSetId }
    }

    override suspend fun findById(
        id: Uuid,
        forUpdate: Boolean,
    ): Order? {
        transactions.requireActive()
        return ordersById[id]?.also { if (forUpdate) lockedIds += id }
    }

    override suspend fun create(order: Order): Order {
        transactions.requireActive()
        put(order)
        return order
    }

    override suspend fun update(order: Order): Order {
        transactions.requireActive()
        put(order)
        return order
    }

    override suspend fun selectStatusHistoryByOrderId(orderId: Uuid): List<OrderStatusHistory> {
        transactions.requireActive()
        return statusHistory.filter { it.orderId == orderId }
    }

    override suspend fun selectUserStats(userIds: List<Uuid>): Map<Uuid, UserOrderStats> {
        transactions.requireActive()
        return stats.filterKeys { it in userIds }
    }

    override suspend fun findByStatus(
        status: OrderStatus,
        forUpdate: Boolean,
    ): List<Order> {
        transactions.requireActive()
        return all.filter { it.status == status }.onEach { if (forUpdate) lockedIds += it.id.value }
    }

    override suspend fun assignToTrainSet(
        orderId: Uuid,
        trainSetId: Uuid,
        status: OrderStatus,
        totalPrice: BigDecimal,
        locomotivePrice: BigDecimal,
        loadDate: Instant,
        unloadDate: Instant,
    ) {
        transactions.requireActive()
        put(
            ordersById.getValue(orderId).copy(
                trainSetId = trainSetId,
                status = status,
                totalPrice = totalPrice,
                locomotivePrice = locomotivePrice,
                loadDate = loadDate,
                unloadDate = unloadDate,
            ),
        )
    }

    override suspend fun updateStatus(
        orderId: Uuid,
        status: OrderStatus,
        changedAt: Instant,
    ) {
        transactions.requireActive()
        put(ordersById.getValue(orderId).copy(status = status))
        statusHistory += OrderStatusHistory(OrderStatusHistory.Id(Uuid.random()), orderId, status, changedAt)
    }
}

class InMemoryTrainSetRepository(
    private val transactions: FakeTransactionManager,
    vararg trainSets: TrainSet,
) : TrainSetRepository {
    val all = trainSets.toMutableList()

    override suspend fun search(
        page: Int,
        size: Int,
    ): Pair<List<TrainSet>, Long> {
        transactions.requireActive()
        return all.drop(page * size).take(size) to all.size.toLong()
    }

    override suspend fun selectByIds(ids: List<Uuid>): List<TrainSet> {
        transactions.requireActive()
        return all.filter { it.id.value in ids }
    }

    override suspend fun findById(id: Uuid): TrainSet? {
        transactions.requireActive()
        return all.find { it.id.value == id }
    }

    override suspend fun create(trainSet: TrainSet): TrainSet {
        transactions.requireActive()
        all += trainSet
        return trainSet
    }
}

class InMemoryUserRepository(
    private val transactions: FakeTransactionManager,
    vararg users: User,
) : UserRepository {
    private val usersById = users.associateByTo(linkedMapOf()) { it.id }

    /** Uživatelé zapsaní přes [upsert]. */
    val upserted = mutableListOf<User>()

    fun current(user: User): User = usersById.getValue(user.id)

    override suspend fun selectAll(): List<User> {
        transactions.requireActive()
        return usersById.values.toList()
    }

    override suspend fun select(ids: List<User.Id>): List<User> {
        transactions.requireActive()
        return ids.mapNotNull { usersById[it] }
    }

    override suspend fun select(email: User.Email): User? {
        transactions.requireActive()
        return usersById.values.find { it.email == email }
    }

    override suspend fun search(
        page: Int,
        size: Int,
        excludeUserId: Uuid,
    ): Pair<List<User>, Long> {
        transactions.requireActive()
        val matching = usersById.values.filter { it.id.value != excludeUserId }
        return matching.drop(page * size).take(size) to matching.size.toLong()
    }

    override suspend fun updateBlocked(
        id: User.Id,
        isBlocked: Boolean,
    ): User? {
        transactions.requireActive()
        return usersById.computeIfPresent(id) { _, user -> user.copy(isBlocked = isBlocked) }
    }

    override suspend fun upsert(user: User) {
        transactions.requireActive()
        usersById[user.id] = user
        upserted += user
    }
}

class InMemoryStationRepository(
    private val transactions: FakeTransactionManager,
    private val stations: List<Station> = SampleStation.ALL,
) : StationRepository {
    override suspend fun select(): List<Station> {
        transactions.requireActive()
        return stations
    }

    override suspend fun <I> select(value: I): List<Station> {
        transactions.requireActive()
        return stations.filter { it.id == value }
    }

    override suspend fun select(value: List<Station.Id>): List<Station> {
        transactions.requireActive()
        return stations.filter { it.id in value }
    }

    override suspend fun search(
        query: String?,
        pageRequest: PageRequest,
    ): Page<Station> = throw NotImplementedError()
}

class InMemoryCargoTypeRepository(
    private val transactions: FakeTransactionManager,
    private val cargoTypes: List<CargoType> = SampleCargoType.ALL,
) : CargoTypeRepository {
    override suspend fun select(): List<CargoType> {
        transactions.requireActive()
        return cargoTypes
    }

    override suspend fun <I> select(value: I): List<CargoType> {
        transactions.requireActive()
        return cargoTypes.filter { it.id == value }
    }

    override suspend fun select(ids: List<CargoType.Id>): List<CargoType> {
        transactions.requireActive()
        return cargoTypes.filter { it.id in ids }
    }
}

class InMemoryWagonRepository(
    private val transactions: FakeTransactionManager,
    private val wagons: List<Wagon> = SampleWagon.ALL,
) : WagonRepository {
    override suspend fun selectByIds(ids: List<Long>): List<Wagon> {
        transactions.requireActive()
        return wagons.filter { it.id.value in ids }
    }

    override suspend fun findByName(name: String): Wagon? {
        transactions.requireActive()
        return wagons.find { it.name == name }
    }
}

class InMemoryLocomotiveRepository(
    private val transactions: FakeTransactionManager,
    private val locomotives: List<Locomotive> = SampleLocomotive.ALL,
) : LocomotiveRepository {
    override suspend fun select(): List<Locomotive> {
        transactions.requireActive()
        return locomotives
    }

    override suspend fun <I> select(value: I): List<Locomotive> {
        transactions.requireActive()
        return locomotives.filter { it.id == value }
    }

    override suspend fun select(ids: List<Locomotive.Id>): List<Locomotive> {
        transactions.requireActive()
        return locomotives.filter { it.id in ids }
    }
}

/** Vrátí uzel pro každé požadované ID. */
class InMemoryRailwayNodeRepository(
    private val transactions: FakeTransactionManager,
) : RailwayNodeRepository {
    override suspend fun selectByIds(ids: List<Uuid>): List<RailwayNode> {
        transactions.requireActive()
        return ids.map { RailwayNode(RailwayNode.Id(it), latitude = 50.0, longitude = 15.0) }
    }
}

class InMemoryRailwayGraphRepository(
    private val transactions: FakeTransactionManager,
    private val edges: List<RailwayEdge> = emptyList(),
    private val shortestPath: List<Uuid> = emptyList(),
) : RailwayGraphRepository {
    var edgeQueryCount = 0
        private set

    override suspend fun selectEdgesBetweenNodes(nodeIds: List<Uuid>): List<RailwayEdge> {
        transactions.requireActive()
        edgeQueryCount++
        return edges.filter { it.nodeAId in nodeIds && it.nodeBId in nodeIds }
    }

    override suspend fun findShortestPath(
        from: Uuid,
        to: Uuid,
    ): List<Uuid> {
        transactions.requireActive()
        return shortestPath
    }
}
