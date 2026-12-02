package cz.feicargo.order.service

data class OrderStatusSyncResult(
    val movedToInTransitCount: Int,
    val movedToDeliveredCount: Int,
)

interface OrderStatusSyncService {
    suspend fun syncOrderStatuses(): OrderStatusSyncResult
}
