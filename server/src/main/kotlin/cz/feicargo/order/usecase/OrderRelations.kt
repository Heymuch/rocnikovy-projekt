package cz.feicargo.order.usecase

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.cargotype.persistence.CargoTypeRepository
import cz.feicargo.commons.usecase.Include
import cz.feicargo.commons.usecase.loadIf
import cz.feicargo.order.entity.Order
import cz.feicargo.route.entity.RailwayNode
import cz.feicargo.route.persistence.RailwayNodeRepository
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.TrainSetRepository
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import cz.feicargo.wagon.entity.Wagon
import cz.feicargo.wagon.persistence.WagonRepository

/** Související data k objednávkám; `null` znamená, že je klient nepožadoval. */
data class OrderRelations(
    val trainSets: List<TrainSet>? = null,
    val cargoTypes: List<CargoType>? = null,
    val stations: List<Station>? = null,
    val wagons: List<Wagon>? = null,
    val users: List<User>? = null,
    val railwayNodes: List<RailwayNode>? = null,
)

/**
 * Načte související data k objednávkám podle požadovaných [Include].
 * Volá se uvnitř transakce.
 */
class OrderRelationsLoader(
    private val trainSetRepository: TrainSetRepository,
    private val cargoTypeRepository: CargoTypeRepository,
    private val stationRepository: StationRepository,
    private val wagonRepository: WagonRepository,
    private val userRepository: UserRepository,
    private val railwayNodeRepository: RailwayNodeRepository,
) {
    suspend fun load(
        orders: List<Order>,
        includes: Set<Include>,
    ): OrderRelations? {
        if (orders.isEmpty() || includes.isEmpty()) return null

        val cargoes = orders.mapNotNull { it.cargo }
        val routes = orders.mapNotNull { it.route }

        return OrderRelations(
            trainSets =
                includes.loadIf(Include.TRAIN_SET) {
                    trainSetRepository.selectByIds(orders.mapNotNull { it.trainSetId }.distinct())
                },
            cargoTypes =
                includes.loadIf(Include.CARGO_TYPE) {
                    cargoTypeRepository.selectById(cargoes.map { CargoType.Id(it.cargoTypeId) }.distinct())
                },
            stations =
                includes.loadIf(Include.STATION) {
                    val stationIds = routes.flatMap { listOf(it.stationFrom, it.stationTo) }.distinct()
                    stationRepository.selectByIds(stationIds.map { Station.Id(it) })
                },
            wagons =
                includes.loadIf(Include.WAGON) {
                    wagonRepository.selectByIds(cargoes.map { it.wagonId }.distinct())
                },
            users =
                includes.loadIf(Include.USER) {
                    userRepository.select(orders.map { User.Id(it.userId) }.distinct())
                },
            railwayNodes =
                includes.loadIf(Include.RAILWAY_NODE) {
                    railwayNodeRepository.selectByIds(routes.flatMap { it.route }.distinct())
                },
        )
    }
}
