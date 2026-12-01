package cz.feicargo.trainset.service.implementation

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import cz.feicargo.order.entity.Order
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.route.service.RouteService
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.TrainSetRepository
import cz.feicargo.trainset.service.TrainAssemblyResult
import cz.feicargo.trainset.service.TrainAssemblyService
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
    private val transactionManager: TransactionManager,
) : TrainAssemblyService {

    companion object {
        // Minimální naplnění vlaku (70 %) vůči NEJVĚTŠÍ kapacitě ze všech lokomotiv pro okamžité vypravení
        private const val CAPACITY_UTILIZATION_THRESHOLD = 0.70

        // Pokud zbývá do preferredDeparture 72 hodin (3 dny) nebo méně, objednávka je urgentní
        private const val URGENT_DEPARTURE_HOURS = 72L

        // Odhadovaná průměrná rychlost nákladního vlaku v km/h
        private const val AVERAGE_FREIGHT_SPEED_KMH = 60.0

        // Čas na naložení před odjezdem (hodiny)
        private const val LOAD_HOURS_BEFORE_DEPARTURE = 6L

        // Čas na vyložení po příjezdu a expirace soupravy (hodiny)
        private const val UNLOAD_HOURS_AFTER_ARRIVAL = 6L
    }

    private data class CandidateOrder(
        val order: Order,
        val routeNodes: List<Uuid>,
        val routeLengthKm: Double,
        val grossWeight: Double, // brutto hmotnost = čistý náklad + (počet vagónů * vlastní váha vagónu)
    )

    private data class GroupDraft(
        val items: MutableList<CandidateOrder>,
        var grossWeight: Double,
        var earliestDeparture: Instant, // nejdřívější možný odjezd vlaku (nesmí být dříve než preferredDeparture ani než "teď + naložení")
        var latestDeparture: Instant,   // nejpozdější možný odjezd vlaku (aby stihl preferredArrival)
        val travelDuration: Duration,
    )

    // Celé sestavování běží v JEDNÉ transakci. Objednávky ve frontě se na jejím začátku zamknou (SELECT ... FOR UPDATE),
    // takže je během sestavování nikdo nemůže upravit ani smazat a souběžný běh sestavování počká, než tento skončí.
    // Po odemčení PostgreSQL znovu vyhodnotí podmínku status = 'IN_QUEUE', takže už potvrzené objednávky druhý běh nevidí.
    override suspend fun assembleTrains(): TrainAssemblyResult = transactionManager.newTransaction {
        val now = Instant.now()
        val urgentThreshold = now.plus(URGENT_DEPARTURE_HOURS, ChronoUnit.HOURS)

        // Vlak nesmí odjet dřív, než se stihne naložit. Běžně to nehraje roli (odjezd je min. 7 dní dopředu),
        // ale po výpadku aplikace se tím odjezd posune z minulosti na nejbližší možný termín.
        val notBefore = now.plus(LOAD_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS)

        // 1. Načteme a zamkneme čekající objednávky, seznam lokomotiv (od nejlevnější) a potřebné vagóny
        val queuedOrders = orderRepository.findByStatus("IN_QUEUE", forUpdate = true)
        val locomotives = locomotiveRepository.selectAll().sortedBy { it.fixedRentPrice }
        val wagonIds = queuedOrders.mapNotNull { it.cargo?.wagonId }.distinct()
        val wagonsById = wagonRepository.selectByIds(wagonIds).associateBy { it.id.value }

        if (queuedOrders.isEmpty() || locomotives.isEmpty()) {
            return@newTransaction TrainAssemblyResult(0, 0, emptyList())
        }

        val maxLocomotiveCapacity = locomotives.maxOf { it.maxTowingWeight }

        // 2. Připravíme kandidáty a rozdělíme je na samostatné celky podle přesné trasy (routeNodes)
        val ordersByRoute = queuedOrders.mapNotNull { order ->
            val routeNodes = order.route?.route ?: return@mapNotNull null
            val cargo = order.cargo ?: return@mapNotNull null
            val wagon = wagonsById[cargo.wagonId] ?: return@mapNotNull null
            if (routeNodes.size < 2) return@mapNotNull null

            val routeLengthKm = routeService.calculateRouteLengthKm(routeNodes)
            val grossWeight = cargo.weight + (cargo.wagonCount * wagon.tareWeight)

            CandidateOrder(
                order = order,
                routeNodes = routeNodes,
                routeLengthKm = routeLengthKm,
                grossWeight = grossWeight,
            )
        }.groupBy { it.routeNodes }

        val createdCodes = mutableListOf<String>()
        var assignedOrdersCount = 0
        var unfulfillableOrdersCount = 0

        // 3. Každou trasu řešíme zvlášť; objednávky řadíme podle nejbližšího preferredDeparture
        for ((routeNodes, routeOrders) in ordersByRoute) {
            val pool = routeOrders
                .sortedBy { it.order.preferredDeparture }
                .toMutableList()
            val travelDuration = estimateTravelDuration(routeOrders.first().routeLengthKm)

            while (pool.isNotEmpty()) {
                val seed = pool.removeAt(0)

                // Nejdřívější možný odjezd: preferredDeparture, ale ne dřív než "teď + čas na naložení"
                val seedEarliestDeparture = maxOf(seed.order.preferredDeparture, notBefore)
                // Nejpozdější možný odjezd vlaku, aby tato objednávka stihla svůj preferredArrival
                val seedLatestDeparture = seed.order.preferredArrival.minus(travelDuration)

                // Objednávku už nejde stihnout (typicky po delším výpadku aplikace), nebo je sama těžší než max lokomotiva.
                // Zůstává ve frontě, nevypravíme ji.
                // TODO: přepnout do samostatného stavu (např. EXPIRED) + notifikace uživateli - vyřešíme se stavy později
                if (seedEarliestDeparture.isAfter(seedLatestDeparture) || seed.grossWeight > maxLocomotiveCapacity) {
                    unfulfillableOrdersCount++
                    continue
                }

                val draft = GroupDraft(
                    items = mutableListOf(seed),
                    grossWeight = seed.grossWeight,
                    earliestDeparture = seedEarliestDeparture,
                    latestDeparture = seedLatestDeparture,
                    travelDuration = travelDuration,
                )

                // 4. Zkoušíme přidávat další objednávky ze stejné trasy (včetně 3., 4. atd.),
                // dokud se vejdou na váhu a zachovají neprázdný interval odjezdu [earliestDeparture, latestDeparture]
                val iter = pool.iterator()
                while (iter.hasNext()) {
                    val candidate = iter.next()
                    val combinedWeight = draft.grossWeight + candidate.grossWeight
                    if (combinedWeight > maxLocomotiveCapacity) continue

                    val candidateEarliestDeparture = maxOf(candidate.order.preferredDeparture, notBefore)
                    val candidateLatestDeparture = candidate.order.preferredArrival.minus(draft.travelDuration)
                    val nextEarliest = maxOf(draft.earliestDeparture, candidateEarliestDeparture)
                    val nextLatest = minOf(draft.latestDeparture, candidateLatestDeparture)

                    // Pokud se intervaly odjezdu vůbec neprotínají, objednávku nepřidáme
                    if (nextEarliest.isAfter(nextLatest)) continue

                    draft.items.add(candidate)
                    draft.grossWeight = combinedWeight
                    draft.earliestDeparture = nextEarliest
                    draft.latestDeparture = nextLatest
                    iter.remove()
                }

                // 5. Naplnění měříme vůči NEJVĚTŠÍ lokomotivě (= "plný vlak").
                // Kdybychom ho měřili vůči nejmenší vyhovující lokomotivě, malé objednávky by odjížděly hned samy
                // a ke spojování by skoro nedocházelo.
                val utilization = draft.grossWeight / maxLocomotiveCapacity
                val isCapacityMet = utilization >= CAPACITY_UTILIZATION_THRESHOLD
                val isUrgent = draft.items.any { !it.order.preferredDeparture.isAfter(urgentThreshold) }

                // Vypravíme jen pokud je >= 70 % naplnění NEBO je alespoň jedna objednávka urgentní
                if (!isCapacityMet && !isUrgent) {
                    // Vlak zatím nevypravíme. Seed zůstává ve frontě do dalšího běhu, ostatní objednávky
                    // vrátíme do poolu, aby mohly v tomto běhu vytvořit skupinu s jinými objednávkami.
                    if (draft.items.size > 1) {
                        pool.addAll(draft.items.drop(1))
                        pool.sortBy { it.order.preferredDeparture }
                    }
                    continue
                }

                // 6. Najdeme nejlevnější lokomotivu, která utáhne celou sestavenou skupinu
                // (vždy existuje, protože draft.grossWeight <= maxLocomotiveCapacity)
                val locomotive = selectCheapestLocomotive(locomotives, draft.grossWeight) ?: continue

                val departureDate = draft.earliestDeparture
                val arrivalDate = departureDate.plus(draft.travelDuration)
                val expirationDate = arrivalDate.plus(UNLOAD_HOURS_AFTER_ARRIVAL, ChronoUnit.HOURS)
                val loadDate = departureDate.minus(LOAD_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS)
                val unloadDate = arrivalDate.plus(UNLOAD_HOURS_AFTER_ARRIVAL, ChronoUnit.HOURS)

                val trainSetId = Uuid.random()
                val trainCode = "TRAIN-${LocalDate.now().year}-${trainSetId.toString().substring(0, 6).uppercase()}"

                val newTrainSet = TrainSet(
                    id = TrainSet.Id(trainSetId),
                    code = trainCode,
                    locomotiveId = locomotive.id.value,
                    stationFrom = routeNodes.first(),
                    stationTo = routeNodes.last(),
                    departureDate = departureDate,
                    arrivalDate = arrivalDate,
                    expirationDate = expirationDate,
                )

                // U všech objednávek na stejné trase je délka stejná -> lokomotivu dělíme rovným dílem
                val equalShare = 1.0 / draft.items.size
                val newLocomotivePrice = BigDecimal
                    .valueOf(locomotive.fixedRentPrice * equalShare)
                    .setScale(2, RoundingMode.HALF_UP)

                // 7. Založíme vlak a aktualizujeme všechny přiřazené objednávky (stále v téže transakci)
                trainSetRepository.create(newTrainSet)

                draft.items.forEach { item ->
                    val newTotalPrice = (item.order.totalPrice - item.order.locomotivePrice) + newLocomotivePrice

                    orderRepository.assignToTrainSet(
                        orderId = item.order.id.value,
                        trainSetId = trainSetId,
                        status = "CONFIRMED",
                        totalPrice = newTotalPrice,
                        locomotivePrice = newLocomotivePrice,
                        loadDate = loadDate,
                        unloadDate = unloadDate,
                    )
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
        )
    }

    // Vrátí nejlevnější lokomotivu (seznam je seřazený podle fixedRentPrice), která utáhne grossWeight
    private fun selectCheapestLocomotive(locomotives: List<Locomotive>, grossWeight: Double): Locomotive? =
        locomotives.firstOrNull { it.maxTowingWeight >= grossWeight }

    // Spočítá dobu jízdy v minutách podle vzdálenosti a průměrné rychlosti (minimálně 30 minut)
    private fun estimateTravelDuration(routeLengthKm: Double): Duration {
        val travelMinutes = ceil((routeLengthKm / AVERAGE_FREIGHT_SPEED_KMH) * 60.0).toLong().coerceAtLeast(30L)
        return Duration.ofMinutes(travelMinutes)
    }
}
