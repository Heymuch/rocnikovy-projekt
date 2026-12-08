package cz.feicargo.notification.service

import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import java.math.BigDecimal
import java.time.Instant

interface EmailNotificationService {
    fun sendOrderCreated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    )

    fun sendOrderUpdated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    )

    fun sendOrderCancelled(
        user: User,
        order: Order,
        stationFromName: String?,
        stationToName: String?,
    )

    fun sendOrderConfirmed(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
        finalTotalPrice: BigDecimal,
        loadDate: Instant,
        unloadDate: Instant,
    )

    fun sendOrderInTransit(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    )

    fun sendOrderDelivered(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    )

    fun sendOrderExpired(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        reason: OrderExpirationReason,
    )
}
