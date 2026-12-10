package cz.feicargo.order.usecase

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.Include
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.order.service.OrderCalculationResult
import cz.feicargo.order.service.OrderCalculationService
import cz.feicargo.route.entity.RailwayNode
import cz.feicargo.route.persistence.RailwayNodeRepository
import kotlin.uuid.Uuid

class CalculateOrderUseCase(
    private val orderCalculationService: OrderCalculationService,
    private val railwayNodeRepository: RailwayNodeRepository,
    private val transactionManager: TransactionManager,
) : UseCase<CalculateOrderUseCase.Context, CalculateOrderUseCase.Result> {
    data class Context(
        val stationFrom: Uuid,
        val stationTo: Uuid,
        val cargoTypeId: CargoType.Id,
        val volume: Double,
        val weight: Double,
        val includes: Set<Include>,
    ) : UseCase.Context

    data class Result(
        val calculation: OrderCalculationResult,
        val railwayNodes: List<RailwayNode>?,
    ) : UseCase.Result

    override suspend fun invoke(context: Context): Result {
        val calculation =
            orderCalculationService.calculate(
                stationFrom = context.stationFrom,
                stationTo = context.stationTo,
                cargoTypeId = context.cargoTypeId,
                volume = context.volume,
                weight = context.weight,
            )

        val railwayNodes =
            if (Include.RAILWAY_NODE in context.includes) {
                transactionManager.newTransaction {
                    railwayNodeRepository.selectByIds(calculation.routeNodes.distinct())
                }
            } else {
                null
            }

        return Result(calculation, railwayNodes)
    }
}
