package cz.feicargo.trainset.service.implementation

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.order.entity.OrderRoute
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.route.service.RouteService
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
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
        val route: OrderRoute,
        val grossWeight: Double,
    ) {
        val routeNodes: List<Uuid> get() = route.route
    }

    // Interval, ve kterém může vlak odjet; prázdný, pokud nejdřívější odjezd je po nejpozdějším
    private data class DepartureWindow(
        val earliest: Instant,
        val latest: Instant,
    ) {
        val isEmpty: Boolean get() = earliest.isAfter(latest)

        infix fun intersect(other: DepartureWindow) =
            DepartureWindow(
                earliest = maxOf(earliest, other.earliest),
                latest = minOf(latest, other.latest),
            )
    }

    private class TrainDraft(
        seed: CandidateOrder,
        var window: DepartureWindow,
    ) {
        val items = mutableListOf(seed)
        var grossWeight = seed.grossWeight
            private set

        fun add(
            candidate: CandidateOrder,
            window: DepartureWindow,
        ) {
            items += candidate
            grossWeight += candidate.grossWeight
            this.window = window
        }
    }

    private sealed interface PendingEmail {
        data class Confirmed(
            val user: User,
            val order: Order,
            val stationFromName: String,
            val stationToName: String,
            val trainSet: TrainSet,
            val finalTotalPrice: BigDecimal,
            val loadDate: Instant,
            val unloadDate: Instant,
        ) : PendingEmail

        data class Expired(
            val user: User,
            val order: Order,
            val stationFromName: String,
            val stationToName: String,
            val reason: OrderExpirationReason,
        ) : PendingEmail
    }

    override suspend fun assembleTrains(): TrainAssemblyResult {
        // E-maily se odesílají až po commitu transakce
        val (result, pendingEmails) = transactionManager.newTransaction { assembleInTransaction() }
        pendingEmails.forEach(::send)
        return result
    }

    private suspend fun assembleInTransaction(): Pair<TrainAssemblyResult, List<PendingEmail>> {
        val now = Instant.now()
        val queuedOrders = orderRepository.findByStatus(OrderStatus.IN_QUEUE, forUpdate = true)
        val locomotives = locomotiveRepository.selectAll().sortedBy { it.fixedRentPrice.value }

        if (queuedOrders.isEmpty() || locomotives.isEmpty()) {
            return TrainAssemblyResult(0, 0, emptyList()) to emptyList()
        }

        val run =
            AssemblyRun(
                now = now,
                locomotives = locomotives,
                usersById = loadUsers(queuedOrders),
                stationsById = loadStations(queuedOrders),
            )

        toCandidates(queuedOrders)
            .groupBy { it.routeNodes }
            .forEach { (routeNodes, routeOrders) -> run.assembleRoute(routeNodes, routeOrders) }

        return run.result() to run.pendingEmails
    }

    private suspend fun loadUsers(orders: List<Order>): Map<Uuid, User> =
        userRepository
            .select(orders.map { User.Id(it.userId) }.distinct())
            .associateBy { it.id.value }

    private suspend fun loadStations(orders: List<Order>): Map<Station.Id, Station> =
        stationRepository
            .selectByIds(orders.mapNotNull { it.route }.flatMap { listOf(it.stationFrom, it.stationTo) }.distinct())
            .associateBy { it.id }

    // Objednávky bez trasy, nákladu nebo známého vagónu se do vlaku zařadit nedají
    private suspend fun toCandidates(orders: List<Order>): List<CandidateOrder> {
        val wagonsById =
            wagonRepository
                .selectByIds(orders.mapNotNull { it.cargo?.wagonId }.distinct())
                .associateBy { it.id.value }

        return orders.mapNotNull { order ->
            val route = order.route?.takeIf { it.route.size >= 2 } ?: return@mapNotNull null
            val cargo = order.cargo ?: return@mapNotNull null
            val wagon = wagonsById[cargo.wagonId] ?: return@mapNotNull null

            CandidateOrder(
                order = order,
                route = route,
                grossWeight = cargo.weight + cargo.wagonCount * wagon.tareWeight,
            )
        }
    }

    // Stav jednoho běhu skládání vlaků (v rámci jedné transakce)
    private inner class AssemblyRun(
        private val now: Instant,
        private val locomotives: List<Locomotive>,
        private val usersById: Map<Uuid, User>,
        private val stationsById: Map<Station.Id, Station>,
    ) {
        private val notBefore = now.plus(LOAD_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS)
        private val urgentThreshold = now.plus(URGENT_DEPARTURE_HOURS, ChronoUnit.HOURS)
        private val maxLocomotiveCapacity = locomotives.maxOf { it.maxTowingWeight.value }

        private val createdCodes = mutableListOf<String>()
        private var assignedOrdersCount = 0
        private var unfulfillableOrdersCount = 0
        val pendingEmails = mutableListOf<PendingEmail>()

        fun result() =
            TrainAssemblyResult(
                createdTrainSetsCount = createdCodes.size,
                assignedOrdersCount = assignedOrdersCount,
                createdTrainSetCodes = createdCodes,
                unfulfillableOrdersCount = unfulfillableOrdersCount,
            )

        // Hladově skládá vlaky: nejdřívější objednávka (semínko) + vše, co se k ní vejde váhou i časem
        suspend fun assembleRoute(
            routeNodes: List<Uuid>,
            routeOrders: List<CandidateOrder>,
        ) {
            val travelDuration = estimateTravelDuration(routeService.calculateRouteLengthKm(routeNodes))
            val pool = routeOrders.sortedBy { it.order.preferredDeparture }.toMutableList()

            while (pool.isNotEmpty()) {
                val seed = pool.removeAt(0)
                val seedWindow = departureWindowOf(seed, travelDuration)

                val expirationReason = expirationReasonOf(seed, seedWindow)
                if (expirationReason != null) {
                    expire(seed, expirationReason)
                    continue
                }

                val draft = TrainDraft(seed, seedWindow)
                fill(draft, pool, travelDuration)

                if (isWorthDispatching(draft)) {
                    dispatch(draft, routeNodes, travelDuration)
                } else {
                    // Semínko počká na další běh, ostatní objednávky se zkusí spojit s dalšími semínky
                    val rest = draft.items.drop(1)
                    if (rest.isNotEmpty()) {
                        pool.addAll(rest)
                        pool.sortBy { it.order.preferredDeparture }
                    }
                }
            }
        }

        // Přesune z poolu do vlaku objednávky, které se vejdou kapacitou a mají společné okno odjezdu
        private fun fill(
            draft: TrainDraft,
            pool: MutableList<CandidateOrder>,
            travelDuration: Duration,
        ) {
            val iter = pool.iterator()
            while (iter.hasNext()) {
                val candidate = iter.next()
                if (draft.grossWeight + candidate.grossWeight > maxLocomotiveCapacity) continue

                val window = draft.window intersect departureWindowOf(candidate, travelDuration)
                if (window.isEmpty) continue

                draft.add(candidate, window)
                iter.remove()
            }
        }

        private fun departureWindowOf(
            candidate: CandidateOrder,
            travelDuration: Duration,
        ) = DepartureWindow(
            earliest = maxOf(candidate.order.preferredDeparture, notBefore),
            latest = candidate.order.preferredArrival.minus(travelDuration),
        )

        // Objednávku nelze splnit, pokud ji neutáhne žádná lokomotiva, nebo už nejde stihnout preferovaný příjezd
        private fun expirationReasonOf(
            candidate: CandidateOrder,
            window: DepartureWindow,
        ): OrderExpirationReason? =
            when {
                candidate.grossWeight > maxLocomotiveCapacity -> OrderExpirationReason.EXCEEDS_LOCOMOTIVE_CAPACITY
                window.isEmpty -> OrderExpirationReason.ARRIVAL_NO_LONGER_ACHIEVABLE
                else -> null
            }

        // Vlak se vypraví, je-li dostatečně vytížený, nebo některá objednávka spěchá
        private fun isWorthDispatching(draft: TrainDraft): Boolean {
            val isCapacityMet = draft.grossWeight / maxLocomotiveCapacity >= CAPACITY_UTILIZATION_THRESHOLD
            val isUrgent = draft.items.any { !it.order.preferredDeparture.isAfter(urgentThreshold) }
            return isCapacityMet || isUrgent
        }

        private suspend fun expire(
            candidate: CandidateOrder,
            reason: OrderExpirationReason,
        ) {
            orderRepository.updateStatus(candidate.order.id.value, OrderStatus.EXPIRED, now)
            unfulfillableOrdersCount++

            val user = usersById[candidate.order.userId] ?: return
            pendingEmails +=
                PendingEmail.Expired(
                    user = user,
                    order = candidate.order,
                    stationFromName = stationName(candidate.route.stationFrom),
                    stationToName = stationName(candidate.route.stationTo),
                    reason = reason,
                )
        }

        private suspend fun dispatch(
            draft: TrainDraft,
            routeNodes: List<Uuid>,
            travelDuration: Duration,
        ) {
            val locomotive = locomotives.firstOrNull { it.maxTowingWeight.value >= draft.grossWeight } ?: return

            val departureDate = draft.window.earliest
            val arrivalDate = departureDate.plus(travelDuration)
            val loadDate = departureDate.minus(LOAD_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS)
            val unloadDate = arrivalDate.plus(UNLOAD_HOURS_AFTER_ARRIVAL, ChronoUnit.HOURS)

            val trainSetId = Uuid.random()
            val trainSet =
                TrainSet(
                    id = TrainSet.Id(trainSetId),
                    code = trainCodeOf(trainSetId),
                    locomotiveId = locomotive.id.value,
                    stationFrom = routeNodes.first(),
                    stationTo = routeNodes.last(),
                    departureDate = departureDate,
                    arrivalDate = arrivalDate,
                    expirationDate = unloadDate,
                )
            trainSetRepository.create(trainSet)

            // Pronájem lokomotivy se dělí rovným dílem mezi objednávky ve vlaku
            val locomotivePriceShare =
                BigDecimal
                    .valueOf(locomotive.fixedRentPrice.value)
                    .divide(BigDecimal.valueOf(draft.items.size.toLong()), 2, RoundingMode.HALF_UP)

            draft.items.forEach { item ->
                val order = item.order
                val totalPrice = order.totalPrice - order.locomotivePrice + locomotivePriceShare

                orderRepository.assignToTrainSet(
                    orderId = order.id.value,
                    trainSetId = trainSetId,
                    status = OrderStatus.CONFIRMED,
                    totalPrice = totalPrice,
                    locomotivePrice = locomotivePriceShare,
                    loadDate = loadDate,
                    unloadDate = unloadDate,
                )

                val user = usersById[order.userId] ?: return@forEach
                pendingEmails +=
                    PendingEmail.Confirmed(
                        user = user,
                        order = order,
                        stationFromName = stationName(item.route.stationFrom),
                        stationToName = stationName(item.route.stationTo),
                        trainSet = trainSet,
                        finalTotalPrice = totalPrice,
                        loadDate = loadDate,
                        unloadDate = unloadDate,
                    )
            }

            createdCodes += trainSet.code
            assignedOrdersCount += draft.items.size
        }

        // U neznámé stanice se místo názvu použije její ID
        private fun stationName(id: Station.Id): String = stationsById[id]?.name?.value ?: id.value.toString()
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

    private fun trainCodeOf(trainSetId: Uuid): String = "TRAIN-${LocalDate.now().year}-${trainSetId.toString().take(6).uppercase()}"

    private fun estimateTravelDuration(routeLengthKm: Double): Duration {
        val travelMinutes = ceil((routeLengthKm / AVERAGE_FREIGHT_SPEED_KMH) * 60.0).toLong().coerceAtLeast(30L)
        return Duration.ofMinutes(travelMinutes)
    }
}
