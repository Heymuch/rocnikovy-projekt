package cz.feicargo.util

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderCargo
import cz.feicargo.order.entity.OrderRoute
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.service.OrderCalculationResult
import cz.feicargo.order.usecase.OrderInput
import cz.feicargo.station.entity.Station
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import cz.feicargo.wagon.entity.Wagon
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import kotlin.uuid.Uuid

// Entity pro jednotkové testy, které běží bez databáze (viz InMemoryRepositories.kt).

/** Vagóny se stejnými parametry jako v migraci `insert_wagons`. */
object SampleWagon {
    val ROOS = wagon(1, "Roos", tare = 24.5, capacity = 65.5, volume = 115.0, rent = 10.0, fixedRent = 1800.0)
    val EAOS = wagon(2, "Eaos", tare = 22.0, capacity = 58.0, volume = 72.0, rent = 9.5, fixedRent = 2000.0)
    val FALNS = wagon(3, "Falns", tare = 24.5, capacity = 65.5, volume = 75.0, rent = 12.0, fixedRent = 2400.0)
    val TADNS = wagon(4, "Tadns", tare = 24.5, capacity = 65.5, volume = 76.0, rent = 12.5, fixedRent = 2200.0)
    val ZACNS = wagon(5, "Zacns", tare = 23.5, capacity = 66.5, volume = 95.0, rent = 16.5, fixedRent = 3200.0)

    val ALL = listOf(ROOS, EAOS, FALNS, TADNS, ZACNS)

    private fun wagon(
        id: Long,
        name: String,
        tare: Double,
        capacity: Double,
        volume: Double,
        rent: Double,
        fixedRent: Double,
    ) = Wagon(
        id = Wagon.Id(id),
        name = name,
        tareWeight = tare,
        netCapacityWeight = capacity,
        grossWeightLimit = tare + capacity,
        volumeCapacity = volume,
        rentPrice = rent,
        fixedRentPrice = fixedRent,
    )
}

/** Lokomotivy se stejnými parametry jako v migraci `insert_locomotives`. */
object SampleLocomotive {
    val EFFISHUNTER = locomotive(1, "CZ LOKO EffiShunter 1000", maxTowingWeight = 1200.0, price = 18000.0)
    val ESO = locomotive(2, "ČD Cargo 363.5 (Eso)", maxTowingWeight = 2000.0, price = 26000.0)
    val TRAXX = locomotive(3, "Bombardier TRAXX F140 MS", maxTowingWeight = 2500.0, price = 38000.0)
    val SKODA = locomotive(4, "Škoda 109E (Emil Zátopek)", maxTowingWeight = 2000.0, price = 42000.0)
    val VECTRON = locomotive(5, "Siemens Vectron MS", maxTowingWeight = 3200.0, price = 48000.0)

    /** Záměrně neseřazené podle ceny. */
    val ALL = listOf(VECTRON, SKODA, EFFISHUNTER, TRAXX, ESO)

    private fun locomotive(
        id: Long,
        name: String,
        maxTowingWeight: Double,
        price: Double,
    ) = Locomotive(
        id = Locomotive.Id(id),
        name = Locomotive.Name(name),
        maxTowingWeight = Locomotive.Weight(maxTowingWeight),
        maxSpeed = Locomotive.Speed(120.0),
        fixedRentPrice = Locomotive.Price(price),
    )
}

object SampleCargoType {
    val WOOD = CargoType(CargoType.Id(1), CargoType.Name("WOOD"))
    val COAL = CargoType(CargoType.Id(2), CargoType.Name("COAL"))
    val IRON_ORE = CargoType(CargoType.Id(3), CargoType.Name("IRON_ORE"))
    val BULK_MATERIALS = CargoType(CargoType.Id(4), CargoType.Name("BULK_MATERIALS"))
    val LIQUID_CHEMICALS = CargoType(CargoType.Id(5), CargoType.Name("LIQUID_CHEMICALS"))

    val ALL = listOf(WOOD, COAL, IRON_ORE, BULK_MATERIALS, LIQUID_CHEMICALS)
}

object SampleStation {
    val PRAHA = station(TestStation.PRAHA, "Praha")
    val OSTRAVA = station(TestStation.OSTRAVA, "Ostrava")
    val BRNO = station(TestStation.BRNO, "Brno")

    val ALL = listOf(PRAHA, OSTRAVA, BRNO)

    private fun station(
        id: String,
        name: String,
    ) = Station(Station.Id(Uuid.parse(id)), Station.Name(name))
}

object SampleUser {
    val HARRY = user(TestUser.CUSTOMER, "Harry Potter")
    val RON = user(TestUser.OTHER_CUSTOMER, "Ron Weasley")

    private fun user(
        user: TestUser,
        name: String,
    ) = User(User.Id(Uuid.parse(user.id)), User.Email(user.email), User.Name(name), isBlocked = false)
}

/** Mezilehlý uzel trasy mezi stanicemi. */
val SAMPLE_NODE: Uuid = Uuid.parse("11111111-1111-1111-1111-111111111111")

/** Objednávka uhlí z Prahy do Ostravy čekající ve frontě; ceny odpovídají příkladu v `project.md` (8.3). */
fun sampleOrder(
    user: User = SampleUser.HARRY,
    status: OrderStatus = OrderStatus.IN_QUEUE,
    trainSetId: Uuid? = null,
    name: String = "Uhlí pro elektrárnu",
    preferredDeparture: Instant = daysFromNow(10),
    preferredArrival: Instant = preferredDeparture.plus(Duration.ofDays(4)),
    routeNodes: List<Uuid> = listOf(SampleStation.PRAHA.id.value, SAMPLE_NODE, SampleStation.OSTRAVA.id.value),
    weight: Double = 300.0,
    wagonCount: Int = 6,
    wagonId: Long = SampleWagon.EAOS.id.value,
): Order {
    val id = Uuid.random()
    return Order(
        id = Order.Id(id),
        userId = user.id.value,
        trainSetId = trainSetId,
        name = name,
        status = status,
        code = "ORD-${id.toString().take(8).uppercase()}",
        totalPrice = BigDecimal("98094.00"),
        locomotivePrice = BigDecimal("48000.00"),
        loadDate = null,
        unloadDate = null,
        preferredDeparture = preferredDeparture,
        preferredArrival = preferredArrival,
        route =
            OrderRoute(
                id = OrderRoute.Id(Uuid.random()),
                orderId = id,
                stationFrom = SampleStation.PRAHA.id,
                stationTo = SampleStation.OSTRAVA.id,
                route = routeNodes,
            ),
        cargo =
            OrderCargo(
                id = OrderCargo.Id(Uuid.random()),
                orderId = id,
                cargoTypeId = SampleCargoType.COAL.id.value,
                volume = 250.0,
                weight = weight,
                wagonId = wagonId,
                wagonCount = wagonCount,
            ),
    )
}

fun sampleTrainSet(
    departureDate: Instant = daysFromNow(10),
    arrivalDate: Instant = departureDate.plus(Duration.ofHours(6)),
) = TrainSet(
    id = TrainSet.Id(Uuid.random()),
    code = "TRAIN-2026-ABC123",
    locomotiveId = SampleLocomotive.TRAXX.id.value,
    stationFrom = SampleStation.PRAHA.id.value,
    stationTo = SampleStation.OSTRAVA.id.value,
    departureDate = departureDate,
    arrivalDate = arrivalDate,
    expirationDate = arrivalDate.plus(Duration.ofHours(6)),
)

/** Platný vstup objednávky; odpovídá mu [sampleCalculation]. */
fun sampleOrderInput(
    name: String = "Uhlí pro teplárnu",
    preferredDeparture: Instant = daysFromNow(30),
    preferredArrival: Instant = daysFromNow(40),
) = OrderInput(
    name = name,
    preferredDeparture = preferredDeparture,
    preferredArrival = preferredArrival,
    stationFrom = SampleStation.BRNO.id.value,
    stationTo = SampleStation.OSTRAVA.id.value,
    cargoTypeId = SampleCargoType.WOOD.id.value,
    volume = 100.0,
    weight = 50.5,
)

fun sampleCalculation() =
    OrderCalculationResult(
        cargoType = SampleCargoType.WOOD,
        wagon = SampleWagon.ROOS,
        wagonCount = 1,
        routeNodes = listOf(SampleStation.BRNO.id.value, SAMPLE_NODE, SampleStation.OSTRAVA.id.value),
        routeLengthKm = 170.0,
        wagonFixedPrice = BigDecimal("1800.00"),
        wagonDistancePrice = BigDecimal("1700.00"),
        wagonsTotalPrice = BigDecimal("3500.00"),
        energyPrice = BigDecimal("1530.00"),
        maxLocomotivePrice = BigDecimal("48000.00"),
        totalPrice = BigDecimal("53030.00"),
        remainingWeightCapacity = 15.0,
        remainingVolumeCapacity = 15.0,
    )
