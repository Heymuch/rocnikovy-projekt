package cz.feicargo.order.service.implementation

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.order.service.OrderStatusSyncResult
import cz.feicargo.order.service.OrderStatusSyncService
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.TrainSetRepository
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import java.time.Instant

class OrderStatusSyncServiceImpl(
    private val orderRepository: OrderRepository,
    private val trainSetRepository: TrainSetRepository,
    private val userRepository: UserRepository,
    private val stationRepository: StationRepository,
    private val emailNotificationService: EmailNotificationService,
    private val transactionManager: TransactionManager,
) : OrderStatusSyncService {
    private data class PendingStatusEmail(
        val user: User,
        val order: Order,
        val trainSet: TrainSet,
        val stationFromName: String,
        val stationToName: String,
    )

    private data class SyncTransactionOutcome(
        val result: OrderStatusSyncResult,
        val inTransitEmails: List<PendingStatusEmail>,
        val deliveredEmails: List<PendingStatusEmail>,
    )

    override suspend fun syncOrderStatuses(): OrderStatusSyncResult {
        val outcome =
            transactionManager.newTransaction {
                val now = Instant.now()

                val confirmedOrders = orderRepository.findByStatus(OrderStatus.CONFIRMED, forUpdate = true)
                val inTransitOrders = orderRepository.findByStatus(OrderStatus.IN_TRANSIT, forUpdate = true)

                val allCandidateOrders = confirmedOrders + inTransitOrders
                if (allCandidateOrders.isEmpty()) {
                    return@newTransaction SyncTransactionOutcome(
                        result = OrderStatusSyncResult(0, 0),
                        inTransitEmails = emptyList(),
                        deliveredEmails = emptyList(),
                    )
                }

                // Hromadné načtení vlaků, uživatelů a stanic
                val trainSetIds = allCandidateOrders.mapNotNull { it.trainSetId }.distinct()
                val trainSetsById = trainSetRepository.selectByIds(trainSetIds).associateBy { it.id.value }

                val userIds = allCandidateOrders.map { User.Id(it.userId) }.distinct()
                val usersById = userRepository.select(userIds).associateBy { it.id.value }

                val stationIds =
                    allCandidateOrders.mapNotNull { it.route }.flatMap { listOf(it.stationFrom, it.stationTo) } +
                        trainSetsById.values.flatMap { listOf(Station.Id(it.stationFrom), Station.Id(it.stationTo)) }
                val stationsById = stationRepository.selectByIds(stationIds.distinct()).associateBy { it.id }

                val inTransitEmails = mutableListOf<PendingStatusEmail>()
                val deliveredEmails = mutableListOf<PendingStatusEmail>()

                // CONFIRMED -> IN_TRANSIT
                var movedToInTransit = 0
                for (order in confirmedOrders) {
                    val trainSet = order.trainSetId?.let { trainSetsById[it] } ?: continue
                    if (!trainSet.departureDate.isAfter(now)) {
                        orderRepository.updateStatus(
                            orderId = order.id.value,
                            status = OrderStatus.IN_TRANSIT,
                            changedAt = now,
                        )
                        movedToInTransit++

                        buildPendingEmail(order, trainSet, usersById, stationsById)?.let {
                            inTransitEmails.add(it)
                        }
                    }
                }

                // IN_TRANSIT -> DELIVERED
                val ordersToCheckForDelivery =
                    inTransitOrders +
                        confirmedOrders.filter { order ->
                            val trainSet = order.trainSetId?.let { trainSetsById[it] }
                            trainSet != null && !trainSet.departureDate.isAfter(now)
                        }

                val deliveredTimestamp = now.plusMillis(1)
                var movedToDelivered = 0
                for (order in ordersToCheckForDelivery) {
                    val trainSet = order.trainSetId?.let { trainSetsById[it] } ?: continue
                    if (!trainSet.arrivalDate.isAfter(now)) {
                        orderRepository.updateStatus(
                            orderId = order.id.value,
                            status = OrderStatus.DELIVERED,
                            changedAt = deliveredTimestamp,
                        )
                        movedToDelivered++

                        buildPendingEmail(order, trainSet, usersById, stationsById)?.let {
                            deliveredEmails.add(it)
                        }
                    }
                }

                SyncTransactionOutcome(
                    result =
                        OrderStatusSyncResult(
                            movedToInTransitCount = movedToInTransit,
                            movedToDeliveredCount = movedToDelivered,
                        ),
                    inTransitEmails = inTransitEmails,
                    deliveredEmails = deliveredEmails,
                )
            }

        // Odeslání e-mailů až po úspěšném uložení do databáze. Pokud vlak mezitím už i dorazil
        // (např. server neběžel), pošleme jen e-mail o doručení, ne oba najednou.
        val deliveredOrderIds = outcome.deliveredEmails.map { it.order.id }.toSet()
        outcome.inTransitEmails
            .filterNot { it.order.id in deliveredOrderIds }
            .forEach { email ->
                emailNotificationService.sendOrderInTransit(
                    user = email.user,
                    order = email.order,
                    trainSet = email.trainSet,
                    stationFromName = email.stationFromName,
                    stationToName = email.stationToName,
                )
            }

        outcome.deliveredEmails.forEach { email ->
            emailNotificationService.sendOrderDelivered(
                user = email.user,
                order = email.order,
                trainSet = email.trainSet,
                stationFromName = email.stationFromName,
                stationToName = email.stationToName,
            )
        }

        return outcome.result
    }

    private fun buildPendingEmail(
        order: Order,
        trainSet: TrainSet,
        usersById: Map<kotlin.uuid.Uuid, User>,
        stationsById: Map<Station.Id, Station>,
    ): PendingStatusEmail? {
        val user = usersById[order.userId] ?: return null
        val stationFrom = order.route?.stationFrom ?: Station.Id(trainSet.stationFrom)
        val stationTo = order.route?.stationTo ?: Station.Id(trainSet.stationTo)

        return PendingStatusEmail(
            user = user,
            order = order,
            trainSet = trainSet,
            // U neznámé stanice se místo názvu použije její ID
            stationFromName = stationsById[stationFrom]?.name?.value ?: stationFrom.value.toString(),
            stationToName = stationsById[stationTo]?.name?.value ?: stationTo.value.toString(),
        )
    }
}
