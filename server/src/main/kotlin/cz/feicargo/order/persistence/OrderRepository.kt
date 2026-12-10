package cz.feicargo.order.persistence

import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.entity.OrderStatusHistory
import java.math.BigDecimal
import java.time.Instant
import kotlin.uuid.Uuid

data class UserOrderStats(
    val ordersCount: Int,
    val totalSpent: BigDecimal,
    val lastActivityAt: Instant?,
)

interface OrderRepository {
    suspend fun search(
        page: Int,
        size: Int,
        userId: Uuid?,
    ): Pair<List<Order>, Long>

    suspend fun selectByTrainSetId(trainSetId: Uuid): List<Order>

    suspend fun findById(
        id: Uuid,
        forUpdate: Boolean = false,
    ): Order?

    suspend fun create(order: Order): Order

    suspend fun update(order: Order): Order

    suspend fun selectStatusHistoryByOrderId(orderId: Uuid): List<OrderStatusHistory>

    suspend fun selectUserStats(userIds: List<Uuid>): Map<Uuid, UserOrderStats>

    suspend fun findByStatus(
        status: OrderStatus,
        forUpdate: Boolean = false,
    ): List<Order>

    suspend fun assignToTrainSet(
        orderId: Uuid,
        trainSetId: Uuid,
        status: OrderStatus,
        totalPrice: BigDecimal,
        locomotivePrice: BigDecimal,
        loadDate: Instant,
        unloadDate: Instant,
    )

    suspend fun updateStatus(
        orderId: Uuid,
        status: OrderStatus,
        changedAt: Instant = Instant.now(),
    )
}
