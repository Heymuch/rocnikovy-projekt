package cz.feicargo.trainset.service.implementation

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.route.service.RouteService
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.station.persistence.selectNames
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.TrainSetRepository
import cz.feicargo.trainset.service.TrainAssemblyResult
import cz.feicargo.trainset.service.TrainAssemblyService
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import cz.feicargo.wagon.persistence.WagonRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.collections.emptyList
import kotlin.math.ceil
import kotlin.uuid.Uuid

class TrainAssemblyServiceImpl(
    private val orderRepository: OrderRepository,
    private val trainSetRepository: TrainSetRepository,
    private val wagonRepository: WagonRepository,
    private val locomotiveRepository: LocomotiveRepository,
    private val routeService: RouteService,
    private val userRepository: UserRepository,
    private val stationRepository: StationRepository,
    private val emailNotificationService: EmailNotificationService,
    private val transactionManager: TransactionManager,
) : TrainAssemblyService {
    companion object {
        private const val CAPACITY_UTILIZATION_THRESHOLD = 0.70
        private const val URGENT_DEPARTURE_HOURS = 72L
        private const val AVERAGE_FREIGHT_SPEED_KMH = 60.0
        private const val LOAD_HOURS_BEFORE_DEPARTURE = 6L
        private const val UNLOAD_HOURS_AFTER_ARRIVAL = 6L
    }

    private data class CandidateOrder(
        val order: Order,
        val routeNodes: List<Uuid>,
        val grossWeight: Double,
    )

    private data class GroupDraft(
        val items: MutableList<CandidateOrder>,
        var grossWeight: Double,
        var earliestDeparture: Instant,
        var latestDeparture: Instant,
        val travelDuration: Duration,
    )

    private sealed interface PendingEmail {
        val user: User
        val order: Order
        val stationFromName: String
        val stationToName: String

        data class Confirmed(
            override val user: User,
            override val order: Order,
            override val stationFromName: String,
            override val stationToName: String,
            val trainSet: TrainSet,
            val finalTotalPrice: BigDecimal,
            val loadDate: Instant,
            val unloadDate: Instant,
        ) : PendingEmail

        data class Expired(
            override val user: User,
            override val order: Order,
            override val stationFromName: String,
            override val stationToName: String,
            val reason: OrderExpirationReason,
        ) : PendingEmail
    }

    override suspend fun assembleTrains(): TrainAssemblyResult {
        val (result, pendingEmails) =
            transactionManager.newTransaction {
                val now = Instant.now()
                val urgentThreshold = now.plus(URGENT_DEPARTURE_HOURS, ChronoUnit.HOURS)
                val notBefore = now.plus(LOAD_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS)

                val queuedOrders = orderRepository.findByStatus(OrderStatus.IN_QUEUE, forUpdate = true)
                val locomotives = locomotiveRepository.selectAll().sortedBy { it.fixedRentPrice.value }
                val wagonIds = queuedOrders.mapNotNull { it.cargo?.wagonId }.distinct()
                val wagonsById = wagonRepository.selectByIds(wagonIds).associateBy { it.id.value }

                if (queuedOrders.isEmpty() || locomotives.isEmpty()) {
                    return@newTransaction TrainAssemblyResult(0, 0, emptyList()) to emptyList<PendingEmail>()
                }

                // Hromadné načítání
                val userIds = queuedOrders.map { User.Id(it.userId) }.distinct()
                val usersById = userRepository.select(userIds).associateBy { it.id.value }

                val stationNames =
                    stationRepository.selectNames(
                        queuedOrders.mapNotNull { it.route }.flatMap { listOf(it.stationFrom, it.stationTo) },
                    )

                val maxLocomotiveCapacity = locomotives.maxOf { it.maxTowingWeight.value }

                val ordersByRoute =
                    queuedOrders
                        .mapNotNull { order ->
                            val routeNodes = order.route?.route ?: return@mapNotNull null
                            val cargo = order.cargo ?: return@mapNotNull null
                            val wagon = wagonsById[cargo.wagonId] ?: return@mapNotNull null
                            if (routeNodes.size < 2) return@mapNotNull null

                            val grossWeight = cargo.weight + (cargo.wagonCount * wagon.tareWeight)
                            CandidateOrder(order = order, routeNodes = routeNodes, grossWeight = grossWeight)
                        }.groupBy { it.routeNodes }

                val createdCodes = mutableListOf<String>()
                val emailsToSend = mutableListOf<PendingEmail>()
                var assignedOrdersCount = 0
                var unfulfillableOrdersCount = 0

                for ((routeNodes, routeOrders) in ordersByRoute) {
                    val pool = routeOrders.sortedBy { it.order.preferredDeparture }.toMutableList()
                    val routeLengthKm = routeService.calculateRouteLengthKm(routeNodes)
                    val travelDuration = estimateTravelDuration(routeLengthKm)

                    while (pool.isNotEmpty()) {
                        val seed = pool.removeAt(0)
                        val seedEarliestDeparture = maxOf(seed.order.preferredDeparture, notBefore)
                        val seedLatestDeparture = seed.order.preferredArrival.minus(travelDuration)

                        val expirationReason =
                            expirationReasonOf(
                                seed = seed,
                                earliestDeparture = seedEarliestDeparture,
                                latestDeparture = seedLatestDeparture,
                                maxLocomotiveCapacity = maxLocomotiveCapacity,
                            )
                        if (expirationReason != null) {
                            orderRepository.updateStatus(seed.order.id.value, OrderStatus.EXPIRED, now)
                            unfulfillableOrdersCount++

                            usersById[seed.order.userId]?.let { user ->
                                emailsToSend.add(
                                    PendingEmail.Expired(
                                        user = user,
                                        order = seed.order,
                                        stationFromName = stationNames[seed.order.route?.stationFrom ?: routeNodes.first()],
                                        stationToName = stationNames[seed.order.route?.stationTo ?: routeNodes.last()],
                                        reason = expirationReason,
                                    ),
                                )
                            }
                            continue
                        }

                        val draft =
                            GroupDraft(
                                items = mutableListOf(seed),
                                grossWeight = seed.grossWeight,
                                earliestDeparture = seedEarliestDeparture,
                                latestDeparture = seedLatestDeparture,
                                travelDuration = travelDuration,
                            )

                        val iter = pool.iterator()
                        while (iter.hasNext()) {
                            val candidate = iter.next()
                            val combinedWeight = draft.grossWeight + candidate.grossWeight
                            if (combinedWeight > maxLocomotiveCapacity) continue

                            val candidateEarliestDeparture = maxOf(candidate.order.preferredDeparture, notBefore)
                            val candidateLatestDeparture = candidate.order.preferredArrival.minus(draft.travelDuration)
                            val nextEarliest = maxOf(draft.earliestDeparture, candidateEarliestDeparture)
                            val nextLatest = minOf(draft.latestDeparture, candidateLatestDeparture)

                            if (nextEarliest.isAfter(nextLatest)) continue

                            draft.items.add(candidate)
                            draft.grossWeight = combinedWeight
                            draft.earliestDeparture = nextEarliest
                            draft.latestDeparture = nextLatest
                            iter.remove()
                        }

                        val utilization = draft.grossWeight / maxLocomotiveCapacity
                        val isCapacityMet = utilization >= CAPACITY_UTILIZATION_THRESHOLD
                        val isUrgent = draft.items.any { !it.order.preferredDeparture.isAfter(urgentThreshold) }

                        if (!isCapacityMet && !isUrgent) {
                            if (draft.items.size > 1) {
                                pool.addAll(draft.items.drop(1))
                                pool.sortBy { it.order.preferredDeparture }
                            }
                            continue
                        }

                        val locomotive = selectCheapestLocomotive(locomotives, draft.grossWeight) ?: continue

                        val departureDate = draft.earliestDeparture
                        val arrivalDate = departureDate.plus(draft.travelDuration)
                        val expirationDate = arrivalDate.plus(UNLOAD_HOURS_AFTER_ARRIVAL, ChronoUnit.HOURS)
                        val loadDate = departureDate.minus(LOAD_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS)
                        val unloadDate = arrivalDate.plus(UNLOAD_HOURS_AFTER_ARRIVAL, ChronoUnit.HOURS)

                        val trainSetId = Uuid.random()
                        val trainCode = "TRAIN-${LocalDate.now().year}-${trainSetId.toString().substring(0, 6).uppercase()}"

                        val newTrainSet =
                            TrainSet(
                                id = TrainSet.Id(trainSetId),
                                code = trainCode,
                                locomotiveId = locomotive.id.value,
                                stationFrom = routeNodes.first(),
                                stationTo = routeNodes.last(),
                                departureDate = departureDate,
                                arrivalDate = arrivalDate,
                                expirationDate = expirationDate,
                            )

                        val newLocomotivePrice =
                            BigDecimal
                                .valueOf(locomotive.fixedRentPrice.value)
                                .divide(BigDecimal.valueOf(draft.items.size.toLong()), 2, RoundingMode.HALF_UP)

                        trainSetRepository.create(newTrainSet)

                        draft.items.forEach { item ->
                            val newTotalPrice = (item.order.totalPrice - item.order.locomotivePrice) + newLocomotivePrice

                            orderRepository.assignToTrainSet(
                                orderId = item.order.id.value,
                                trainSetId = trainSetId,
                                status = OrderStatus.CONFIRMED,
                                totalPrice = newTotalPrice,
                                locomotivePrice = newLocomotivePrice,
                                loadDate = loadDate,
                                unloadDate = unloadDate,
                            )

                            usersById[item.order.userId]?.let { user ->
                                emailsToSend.add(
                                    PendingEmail.Confirmed(
                                        user = user,
                                        order = item.order,
                                        stationFromName = stationNames[item.order.route?.stationFrom ?: routeNodes.first()],
                                        stationToName = stationNames[item.order.route?.stationTo ?: routeNodes.last()],
                                        trainSet = newTrainSet,
                                        finalTotalPrice = newTotalPrice,
                                        loadDate = loadDate,
                                        unloadDate = unloadDate,
                                    ),
                                )
                            }
                        }

                        createdCodes.add(trainCode)
                        assignedOrdersCount += draft.items.size
                    }
                }

                TrainAssemblyResult(
                    createdTrainSetsCount = createdCodes.size,
                    assignedOrdersCount = assignedOrdersCount,
                    createdTrainSetCodes = createdCodes,
                    unfulfillableOrdersCount = unfulfillableOrdersCount,
                ) to emailsToSend
            }

        pendingEmails.forEach(::send)

        return result
    }

    // Objednávku nelze splnit, pokud ji neutáhne žádná lokomotiva, nebo už nejde stihnout preferovaný příjezd
    private fun expirationReasonOf(
        seed: CandidateOrder,
        earliestDeparture: Instant,
        latestDeparture: Instant,
        maxLocomotiveCapacity: Double,
    ): OrderExpirationReason? =
        when {
            seed.grossWeight > maxLocomotiveCapacity -> OrderExpirationReason.EXCEEDS_LOCOMOTIVE_CAPACITY
            earliestDeparture.isAfter(latestDeparture) -> OrderExpirationReason.ARRIVAL_NO_LONGER_ACHIEVABLE
            else -> null
        }

    private fun send(email: PendingEmail) {
        when (email) {
            is PendingEmail.Confirmed ->
                emailNotificationService.sendOrderConfirmed(
                    user = email.user,
                    order = email.order,
                    trainSet = email.trainSet,
                    stationFromName = email.stationFromName,
                    stationToName = email.stationToName,
                    finalTotalPrice = email.finalTotalPrice,
                    loadDate = email.loadDate,
                    unloadDate = email.unloadDate,
                )

            is PendingEmail.Expired ->
                emailNotificationService.sendOrderExpired(
                    user = email.user,
                    order = email.order,
                    stationFromName = email.stationFromName,
                    stationToName = email.stationToName,
                    reason = email.reason,
                )
        }
    }

    private fun selectCheapestLocomotive(
        locomotives: List<Locomotive>,
        grossWeight: Double,
    ): Locomotive? = locomotives.firstOrNull { it.maxTowingWeight.value >= grossWeight }

    private fun estimateTravelDuration(routeLengthKm: Double): Duration {
        val travelMinutes = ceil((routeLengthKm / AVERAGE_FREIGHT_SPEED_KMH) * 60.0).toLong().coerceAtLeast(30L)
        return Duration.ofMinutes(travelMinutes)
    }
}
