package cz.feicargo.order.persistence.exposed

import cz.feicargo.commons.persistence.exposed.RawSqlExpression
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.entity.OrderStatusHistory
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.order.persistence.UserOrderStats
import cz.feicargo.trainset.persistence.exposed.TrainSetTable
import kotlinx.coroutines.flow.associateBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.leftJoin
import org.jetbrains.exposed.v1.r2dbc.andWhere
import org.jetbrains.exposed.v1.r2dbc.insert
import org.jetbrains.exposed.v1.r2dbc.insertAndGetId
import org.jetbrains.exposed.v1.r2dbc.select
import org.jetbrains.exposed.v1.r2dbc.update
import java.math.BigDecimal
import java.time.Instant
import kotlin.uuid.Uuid
import kotlin.uuid.toJavaUuid

class OrderExposedRepository : OrderRepository {
    private companion object {
        // Za propadlé a zrušené objednávky zákazník neplatí
        val UNPAID_STATUSES = setOf(OrderStatus.EXPIRED, OrderStatus.CANCELLED)
    }

    private fun selectQuery() = OrderTable.select(OrderTable.columns)

    override suspend fun search(
        page: Int,
        size: Int,
        userId: Uuid?,
    ): Pair<List<Order>, Long> {
        val query =
            OrderTable
                .leftJoin(TrainSetTable, { OrderTable.trainSetId }, { TrainSetTable.id })
                .select(OrderTable.columns)

        if (userId != null) {
            query.andWhere { OrderTable.userId eq userId }
        }

        val totalCount = query.count()

        val effectiveDepartureSql =
            """
            CASE
                WHEN orders.status = 'IN_QUEUE' OR train_sets.departure_date IS NULL THEN orders.preferred_departure
                ELSE train_sets.departure_date
            END
            """.trimIndent()

        val effectiveArrivalSql =
            """
            CASE
                WHEN orders.status = 'IN_QUEUE' OR train_sets.arrival_date IS NULL THEN orders.preferred_arrival
                ELSE train_sets.arrival_date
            END
            """.trimIndent()

        val isUpcomingFirst = "CASE WHEN ($effectiveArrivalSql) >= CURRENT_TIMESTAMP THEN 0 ELSE 1 END"
        val upcomingByDeparture = "CASE WHEN ($effectiveArrivalSql) >= CURRENT_TIMESTAMP THEN ($effectiveDepartureSql) END"
        val pastByDeparture = "CASE WHEN ($effectiveArrivalSql) < CURRENT_TIMESTAMP THEN ($effectiveDepartureSql) END"

        val orderRows =
            query
                .orderBy(
                    RawSqlExpression(isUpcomingFirst) to SortOrder.ASC,
                    RawSqlExpression(upcomingByDeparture) to SortOrder.ASC,
                    RawSqlExpression(pastByDeparture) to SortOrder.DESC,
                ).limit(size)
                .offset((page * size).toLong())
                .toList()

        if (orderRows.isEmpty()) {
            return emptyList<Order>() to totalCount
        }

        val orderIds = orderRows.map { it[OrderTable.id].value }

        val routesByOrderId =
            OrderRouteTable
                .select(OrderRouteTable.columns)
                .where { OrderRouteTable.orderId inList orderIds }
                .map(ResultRow::toOrderRoute)
                .toList()
                .associateBy { it.orderId }

        val cargoesByOrderId =
            OrderCargoTable
                .select(OrderCargoTable.columns)
                .where { OrderCargoTable.orderId inList orderIds }
                .map(ResultRow::toOrderCargo)
                .toList()
                .associateBy { it.orderId }

        val orders =
            orderRows.map { row ->
                val id = row[OrderTable.id].value
                row.toOrder(
                    route = routesByOrderId[id],
                    cargo = cargoesByOrderId[id],
                )
            }

        return orders to totalCount
    }

    override suspend fun selectByTrainSetId(trainSetId: Uuid): List<Order> {
        val ordersRaw =
            selectQuery()
                .where { OrderTable.trainSetId eq trainSetId }
                .map { it }
                .toList()

        if (ordersRaw.isEmpty()) return emptyList()
        val orderIds = ordersRaw.map { it[OrderTable.id].value.let(Order::Id) }
        val uuidList = orderIds.map { it.value }

        val routes =
            OrderRouteTable
                .select(OrderRouteTable.columns)
                .where { OrderRouteTable.orderId inList uuidList }
                .map(ResultRow::toOrderRoute)
                .associateBy { it.orderId }

        val cargoes =
            OrderCargoTable
                .select(OrderCargoTable.columns)
                .where { OrderCargoTable.orderId inList uuidList }
                .map(ResultRow::toOrderCargo)
                .associateBy { it.orderId }

        return ordersRaw.map { row ->
            val oId = row[OrderTable.id].value
            row.toOrder(routes[oId], cargoes[oId])
        }
    }

    override suspend fun findById(
        id: Uuid,
        forUpdate: Boolean,
    ): Order? {
        val row =
            selectQuery()
                .where { OrderTable.id eq id }
                .let { if (forUpdate) it.forUpdate() else it }
                .map { it }
                .toList()
                .firstOrNull() ?: return null

        val route =
            OrderRouteTable
                .select(OrderRouteTable.columns)
                .where { OrderRouteTable.orderId eq id }
                .map(ResultRow::toOrderRoute)
                .toList()
                .firstOrNull()

        val cargo =
            OrderCargoTable
                .select(OrderCargoTable.columns)
                .where { OrderCargoTable.orderId eq id }
                .map(ResultRow::toOrderCargo)
                .toList()
                .firstOrNull()

        return row.toOrder(route, cargo)
    }

    override suspend fun create(order: Order): Order {
        val orderId =
            OrderTable
                .insertAndGetId {
                    it[id] = order.id.value
                    it[userId] = order.userId
                    it[trainSetId] = order.trainSetId
                    it[name] = order.name
                    it[status] = order.status
                    it[code] = order.code
                    it[totalPrice] = order.totalPrice
                    it[locomotivePrice] = order.locomotivePrice
                    it[loadDate] = order.loadDate
                    it[unloadDate] = order.unloadDate
                    it[preferredDeparture] = order.preferredDeparture
                    it[preferredArrival] = order.preferredArrival
                }.value

        val route = order.route ?: throw IllegalStateException("Route is required for a new order")
        OrderRouteTable.insert {
            it[id] = route.id.value
            it[OrderRouteTable.orderId] = orderId
            it[stationFrom] = route.stationFrom.value
            it[stationTo] = route.stationTo.value
            it[OrderRouteTable.route] = route.route.map { node -> node.toJavaUuid() }
        }

        val cargo = order.cargo ?: throw IllegalStateException("Cargo is required for a new order")
        OrderCargoTable.insert {
            it[id] = cargo.id.value
            it[OrderCargoTable.orderId] = orderId
            it[cargoTypeId] = cargo.cargoTypeId
            it[volume] = cargo.volume
            it[weight] = cargo.weight
            it[wagonId] = cargo.wagonId
            it[wagonCount] = cargo.wagonCount
        }

        OrderStatusHistoryTable.insert {
            it[id] = Uuid.random()
            it[OrderStatusHistoryTable.orderId] = orderId
            it[status] = order.status
        }

        return order
    }

    override suspend fun update(order: Order): Order {
        val orderId = order.id.value

        OrderTable.update({ OrderTable.id eq orderId }) {
            it[name] = order.name
            it[totalPrice] = order.totalPrice
            it[locomotivePrice] = order.locomotivePrice
            it[preferredDeparture] = order.preferredDeparture
            it[preferredArrival] = order.preferredArrival
        }

        val route = order.route ?: throw IllegalStateException("Route is required for updating an order.")
        OrderRouteTable.update({ OrderRouteTable.orderId eq orderId }) {
            it[stationFrom] = route.stationFrom.value
            it[stationTo] = route.stationTo.value
            it[OrderRouteTable.route] = route.route.map { node -> node.toJavaUuid() }
        }

        val cargo = order.cargo ?: throw IllegalStateException("Cargo is required for updating an order.")
        OrderCargoTable.update({ OrderCargoTable.orderId eq orderId }) {
            it[cargoTypeId] = cargo.cargoTypeId
            it[volume] = cargo.volume
            it[weight] = cargo.weight
            it[wagonId] = cargo.wagonId
            it[wagonCount] = cargo.wagonCount
        }

        return order
    }

    override suspend fun selectStatusHistoryByOrderId(orderId: Uuid): List<OrderStatusHistory> =
        OrderStatusHistoryTable
            .select(OrderStatusHistoryTable.columns)
            .where { OrderStatusHistoryTable.orderId eq orderId }
            .orderBy(OrderStatusHistoryTable.changedAt to SortOrder.ASC)
            .map(ResultRow::toOrderStatusHistory)
            .toList()

    override suspend fun selectUserStats(userIds: List<Uuid>): Map<Uuid, UserOrderStats> {
        if (userIds.isEmpty()) return emptyMap()

        val orderRows =
            OrderTable
                .select(OrderTable.id, OrderTable.userId, OrderTable.totalPrice, OrderTable.status)
                .where { OrderTable.userId inList userIds }
                .toList()

        if (orderRows.isEmpty()) return emptyMap()

        val orderIds = orderRows.map { it[OrderTable.id].value }

        val lastChangeByOrderId =
            OrderStatusHistoryTable
                .select(OrderStatusHistoryTable.orderId, OrderStatusHistoryTable.changedAt)
                .where {
                    (OrderStatusHistoryTable.orderId inList orderIds) and
                        (OrderStatusHistoryTable.status eq OrderStatus.IN_QUEUE)
                }.toList()
                .groupBy { it[OrderStatusHistoryTable.orderId] }
                .mapValues { (_, rows) -> rows.maxOfOrNull { it[OrderStatusHistoryTable.changedAt] } }

        return orderRows
            .groupBy { it[OrderTable.userId] }
            .mapValues { (_, rows) ->
                UserOrderStats(
                    ordersCount = rows.size,
                    totalSpent =
                        rows
                            .filter { it[OrderTable.status] !in UNPAID_STATUSES }
                            .fold(BigDecimal.ZERO) { acc, row -> acc + row[OrderTable.totalPrice] },
                    lastActivityAt =
                        rows
                            .mapNotNull { lastChangeByOrderId[it[OrderTable.id].value] }
                            .maxOrNull(),
                )
            }
    }

    override suspend fun findByStatus(
        status: OrderStatus,
        forUpdate: Boolean,
    ): List<Order> {
        val orderRows =
            selectQuery()
                .where { OrderTable.status eq status }
                .orderBy(OrderTable.preferredDeparture to SortOrder.ASC)
                .let { if (forUpdate) it.forUpdate() else it }
                .toList()

        if (orderRows.isEmpty()) return emptyList()

        val orderIds = orderRows.map { it[OrderTable.id].value }

        val routesByOrderId =
            OrderRouteTable
                .select(OrderRouteTable.columns)
                .where { OrderRouteTable.orderId inList orderIds }
                .map(ResultRow::toOrderRoute)
                .toList()
                .associateBy { it.orderId }

        val cargoesByOrderId =
            OrderCargoTable
                .select(OrderCargoTable.columns)
                .where { OrderCargoTable.orderId inList orderIds }
                .map(ResultRow::toOrderCargo)
                .toList()
                .associateBy { it.orderId }

        return orderRows.map { row ->
            val id = row[OrderTable.id].value
            row.toOrder(
                route = routesByOrderId[id],
                cargo = cargoesByOrderId[id],
            )
        }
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
        OrderTable.update({ OrderTable.id eq orderId }) {
            it[OrderTable.trainSetId] = trainSetId
            it[OrderTable.status] = status
            it[OrderTable.totalPrice] = totalPrice
            it[OrderTable.locomotivePrice] = locomotivePrice
            it[OrderTable.loadDate] = loadDate
            it[OrderTable.unloadDate] = unloadDate
        }

        OrderStatusHistoryTable.insert {
            it[id] = Uuid.random()
            it[OrderStatusHistoryTable.orderId] = orderId
            it[OrderStatusHistoryTable.status] = status
        }
    }

    override suspend fun updateStatus(
        orderId: Uuid,
        status: OrderStatus,
        changedAt: Instant,
    ) {
        OrderTable.update({ OrderTable.id eq orderId }) {
            it[OrderTable.status] = status
        }

        OrderStatusHistoryTable.insert {
            it[id] = Uuid.random()
            it[OrderStatusHistoryTable.orderId] = orderId
            it[OrderStatusHistoryTable.status] = status
            it[OrderStatusHistoryTable.changedAt] = changedAt
        }
    }
}
