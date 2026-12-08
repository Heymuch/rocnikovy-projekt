package cz.feicargo.notification.service.implementation

import cz.feicargo.notification.sender.AsyncEmailDispatcher
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.notification.template.OrderEmailTemplates
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import java.math.BigDecimal
import java.time.Instant

class EmailNotificationServiceImpl(
    private val dispatcher: AsyncEmailDispatcher,
) : EmailNotificationService {

    override fun sendOrderCreated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    ) = dispatcher.enqueue(
        OrderEmailTemplates.orderCreated(user, order, stationFromName, stationToName, routeLengthKm),
    )

    override fun sendOrderUpdated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    ) = dispatcher.enqueue(
        OrderEmailTemplates.orderUpdated(user, order, stationFromName, stationToName, routeLengthKm),
    )

    override fun sendOrderCancelled(
        user: User,
        order: Order,
        stationFromName: String?,
        stationToName: String?,
    ) = dispatcher.enqueue(
        OrderEmailTemplates.orderCancelled(user, order, stationFromName, stationToName),
    )

    override fun sendOrderConfirmed(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
        finalTotalPrice: BigDecimal,
        loadDate: Instant,
        unloadDate: Instant,
    ) = dispatcher.enqueue(
        OrderEmailTemplates.orderConfirmed(
            user,
            order,
            trainSet,
            stationFromName,
            stationToName,
            finalTotalPrice,
            loadDate,
            unloadDate,
        ),
    )

    override fun sendOrderInTransit(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    ) = dispatcher.enqueue(
        OrderEmailTemplates.orderInTransit(user, order, trainSet, stationFromName, stationToName),
    )

    override fun sendOrderDelivered(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    ) = dispatcher.enqueue(
        OrderEmailTemplates.orderDelivered(user, order, trainSet, stationToName),
    )

    override fun sendOrderExpired(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        reason: OrderExpirationReason,
    ) = dispatcher.enqueue(
        OrderEmailTemplates.orderExpired(user, order, stationFromName, stationToName, reason),
    )
}
