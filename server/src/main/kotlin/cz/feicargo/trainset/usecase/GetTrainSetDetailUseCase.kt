package cz.feicargo.trainset.usecase

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.cargotype.persistence.CargoTypeRepository
import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.Include
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.commons.usecase.loadIf
import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import cz.feicargo.order.entity.Order
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.route.persistence.RailwayNodeRepository
import cz.feicargo.route.service.RouteService
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.TrainSetRepository
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import cz.feicargo.wagon.persistence.WagonRepository
import kotlin.uuid.Uuid

class GetTrainSetDetailUseCase(
    private val trainSetRepository: TrainSetRepository,
    private val orderRepository: OrderRepository,
    private val userRepository: UserRepository,
    private val stationRepository: StationRepository,
    private val locomotiveRepository: LocomotiveRepository,
    private val wagonRepository: WagonRepository,
    private val cargoTypeRepository: CargoTypeRepository,
    private val routeService: RouteService,
    private val railwayNodeRepository: RailwayNodeRepository,
    private val transactionManager: TransactionManager,
) : UseCase<GetTrainSetDetailUseCase.Context, GetTrainSetDetailUseCase.Result> {
    data class Context(
        val trainSetId: Uuid,
        val includes: Set<Include>,
    ) : UseCase.Context

    sealed interface Result : UseCase.Result {
        data class Success(
            val detail: TrainSetDetail,
        ) : Result

        data object NotFound : Result
    }

    override suspend fun invoke(context: Context): Result {
        val trainSet =
            transactionManager.newTransaction {
                trainSetRepository.findById(context.trainSetId)
            } ?: return Result.NotFound

        // Hledání trasy je pomalé, proto mimo transakci s ostatními dotazy
        val route = routeService.findRoute(trainSet.stationFrom, trainSet.stationTo)
        val routeLengthKm = routeService.calculateRouteLengthKm(route)

        return transactionManager.newTransaction {
            val orders = orderRepository.selectByTrainSetId(context.trainSetId)
            val users = userRepository.select(orders.map { User.Id(it.userId) }.distinct())

            Result.Success(
                TrainSetDetail(
                    trainSet = trainSet,
                    orders = orders,
                    usersById = users.associateBy { it.id.value },
                    route = route,
                    routeLengthKm = routeLengthKm,
                    relations = loadRelations(trainSet, orders, route, context.includes),
                ),
            )
        }
    }

    private suspend fun loadRelations(
        trainSet: TrainSet,
        orders: List<Order>,
        route: List<Uuid>,
        includes: Set<Include>,
    ): TrainSetRelations? {
        if (includes.isEmpty()) return null

        val cargoes = orders.mapNotNull { it.cargo }

        return TrainSetRelations(
            locomotives =
                includes.loadIf(Include.LOCOMOTIVE) {
                    locomotiveRepository.selectById(listOf(trainSet.locomotiveId.let(Locomotive::Id)))
                },
            wagons =
                includes.loadIf(Include.WAGON) {
                    wagonRepository.selectByIds(cargoes.map { it.wagonId }.distinct())
                },
            cargoTypes =
                includes.loadIf(Include.CARGO_TYPE) {
                    cargoTypeRepository.selectById(cargoes.map { CargoType.Id(it.cargoTypeId) }.distinct())
                },
            stations =
                includes.loadIf(Include.STATION) {
                    val stationIds =
                        listOf(Station.Id(trainSet.stationFrom), Station.Id(trainSet.stationTo)) +
                            orders.mapNotNull { it.route }.flatMap { listOf(it.stationFrom, it.stationTo) }
                    stationRepository.selectByIds(stationIds.distinct())
                },
            railwayNodes =
                includes.loadIf(Include.RAILWAY_NODE) {
                    railwayNodeRepository.selectByIds(route.distinct())
                },
        )
    }
}
