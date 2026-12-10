package cz.feicargo.order.usecase

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.Include
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatusHistory
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.route.service.RouteService
import kotlin.uuid.Uuid

class GetOrderDetailUseCase(
    private val orderRepository: OrderRepository,
    private val relationsLoader: OrderRelationsLoader,
    private val routeService: RouteService,
    private val transactionManager: TransactionManager,
) : UseCase<GetOrderDetailUseCase.Context, GetOrderDetailUseCase.Result> {
    data class Context(
        val orderId: Uuid,
        val userId: Uuid,
        val isAdmin: Boolean,
        val includes: Set<Include>,
    ) : UseCase.Context

    sealed interface Result : UseCase.Result {
        data class Success(
            val order: Order,
            val statusHistory: List<OrderStatusHistory>,
            val routeLengthKm: Double,
            val relations: OrderRelations?,
        ) : Result

        data object NotFound : Result

        data object Forbidden : Result
    }

    override suspend fun invoke(context: Context): Result =
        transactionManager.newTransaction {
            val order =
                orderRepository.findById(context.orderId)
                    ?: return@newTransaction Result.NotFound

            if (!context.isAdmin && order.userId != context.userId) {
                return@newTransaction Result.Forbidden
            }

            Result.Success(
                order = order,
                statusHistory = orderRepository.selectStatusHistoryByOrderId(context.orderId),
                routeLengthKm = routeService.calculateRouteLengthKm(order.route?.route.orEmpty()),
                relations = relationsLoader.load(listOf(order), context.includes),
            )
        }
}
