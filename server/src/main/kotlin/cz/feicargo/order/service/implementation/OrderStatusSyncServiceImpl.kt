package cz.feicargo.order.service.implementation

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.order.service.OrderStatusSyncResult
import cz.feicargo.order.service.OrderStatusSyncService
import cz.feicargo.trainset.persistence.TrainSetRepository
import java.time.Instant

class OrderStatusSyncServiceImpl(
    private val orderRepository: OrderRepository,
    private val trainSetRepository: TrainSetRepository,
    private val transactionManager: TransactionManager,
) : OrderStatusSyncService {
    override suspend fun syncOrderStatuses(): OrderStatusSyncResult = transactionManager.newTransaction {
        val now = Instant.now()

        // CONFIRMED -> IN_TRANSIT
        val confirmedOrders = orderRepository.findByStatus(OrderStatus.CONFIRMED, forUpdate = true)
        val confirmedTrainSetIds = confirmedOrders.mapNotNull { it.trainSetId }.distinct()
        val confirmedTrainSets = trainSetRepository.selectByIds(confirmedTrainSetIds).associateBy { it.id.value }

        var movedToInTransit = 0
        for (order in confirmedOrders) {
            val trainSet = order.trainSetId?.let { confirmedTrainSets[it] } ?: continue
            if (!trainSet.departureDate.isAfter(now)) {
                orderRepository.updateStatus(
                    orderId = order.id.value,
                    status = OrderStatus.IN_TRANSIT,
                    changedAt = now,
                )
                movedToInTransit++
            }
        }

        // IN_TRANSIT -> DELIVERED
        val inTransitOrders = orderRepository.findByStatus(OrderStatus.IN_TRANSIT, forUpdate = true)
        val inTransitTrainSetIds = inTransitOrders.mapNotNull { it.trainSetId }.distinct()
        val inTransitTrainSets = trainSetRepository.selectByIds(inTransitTrainSetIds).associateBy { it.id.value }

        val deliveredTimestamp = now.plusMillis(1)
        var movedToDelivered = 0
        for (order in inTransitOrders) {
            val trainSet = order.trainSetId?.let { inTransitTrainSets[it] } ?: continue
            if (!trainSet.arrivalDate.isAfter(now)) {
                orderRepository.updateStatus(
                    orderId = order.id.value,
                    status = OrderStatus.DELIVERED,
                    changedAt = deliveredTimestamp,
                )
                movedToDelivered++
            }
        }

        OrderStatusSyncResult(
            movedToInTransitCount = movedToInTransit,
            movedToDeliveredCount = movedToDelivered,
        )
    }
}
