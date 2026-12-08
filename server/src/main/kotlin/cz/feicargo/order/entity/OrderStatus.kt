package cz.feicargo.order.entity

import kotlinx.serialization.Serializable

@Serializable
enum class OrderStatus {
    IN_QUEUE,
    CONFIRMED,
    IN_TRANSIT,
    DELIVERED,
    EXPIRED,
    CANCELLED,
}
