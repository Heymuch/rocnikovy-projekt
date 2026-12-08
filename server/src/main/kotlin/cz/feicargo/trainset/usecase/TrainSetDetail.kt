package cz.feicargo.trainset.usecase

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.order.entity.Order
import cz.feicargo.route.entity.RailwayNode
import cz.feicargo.station.entity.Station
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import cz.feicargo.wagon.entity.Wagon
import java.math.BigDecimal
import kotlin.uuid.Uuid

/** Detail vlakové soupravy s objednávkami, jejich zákazníky a trasou. */
data class TrainSetDetail(
    val trainSet: TrainSet,
    val orders: List<Order>,
    val usersById: Map<Uuid, User>,
    val route: List<Uuid>,
    val routeLengthKm: Double,
    val relations: TrainSetRelations?,
) {
    val totalWagons: Int
        get() = orders.mapNotNull { it.cargo }.sumOf { it.wagonCount }

    val totalPrice: BigDecimal
        get() = orders.fold(BigDecimal.ZERO) { acc, order -> acc + order.totalPrice }
}

/** Související data k soupravě; `null` znamená, že je klient nepožadoval. */
data class TrainSetRelations(
    val stations: List<Station>? = null,
    val locomotives: List<Locomotive>? = null,
    val wagons: List<Wagon>? = null,
    val cargoTypes: List<CargoType>? = null,
    val railwayNodes: List<RailwayNode>? = null,
)
