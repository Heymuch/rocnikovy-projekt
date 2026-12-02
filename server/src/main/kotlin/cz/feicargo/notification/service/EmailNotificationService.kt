package cz.feicargo.notification.service

import cz.feicargo.order.entity.Order
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import java.math.BigDecimal
import java.time.Instant

interface EmailNotificationService {
    suspend fun sendOrderCreated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    )

    suspend fun sendOrderUpdated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    )

    suspend fun sendOrderDeleted(
        user: User,
        order: Order,
        stationFromName: String?,
        stationToName: String?,
    )

    suspend fun sendOrderConfirmed(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
        finalTotalPrice: BigDecimal,
        loadDate: Instant,
        unloadDate: Instant,
    )

    suspend fun sendOrderInTransit(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    )

    suspend fun sendOrderDelivered(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    )
}
