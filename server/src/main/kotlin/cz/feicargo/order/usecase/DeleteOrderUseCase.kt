package cz.feicargo.order.usecase

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import kotlin.uuid.Uuid

class DeleteOrderUseCase(
    private val orderRepository: OrderRepository,
    private val userRepository: UserRepository,
    private val stationRepository: StationRepository,
    private val emailNotificationService: EmailNotificationService,
    private val transactionManager: TransactionManager,
) : UseCase<DeleteOrderUseCase.Context, DeleteOrderUseCase.Result> {

    data class Context(
        val orderId: Uuid,
        val userId: Uuid,
        val isAdmin: Boolean,
    ) : UseCase.Context

    sealed interface Result : UseCase.Result {
        data object Success : Result
        data object NotFound : Result
        data object Forbidden : Result
        data class InvalidStatus(val currentStatus: OrderStatus) : Result
    }

    private data class DeleteOutcome(
        val order: Order,
        val user: User?,
        val stationFromName: String?,
        val stationToName: String?,
    )

    override suspend fun invoke(context: Context): Result {
        val txResult = transactionManager.newTransaction {
            val existingOrder = orderRepository.findById(context.orderId, forUpdate = true)
                ?: return@newTransaction Result.NotFound

            if (!context.isAdmin && existingOrder.userId != context.userId) {
                return@newTransaction Result.Forbidden
            }

            if (existingOrder.status != OrderStatus.IN_QUEUE) {
                return@newTransaction Result.InvalidStatus(existingOrder.status)
            }

            val user = userRepository.select(listOf(User.Id(existingOrder.userId))).firstOrNull()
            val route = existingOrder.route
            val (fromName, toName) = if (route != null) {
                val stationsById = stationRepository
                    .selectByIds(listOf(Station.Id(route.stationFrom), Station.Id(route.stationTo)))
                    .associateBy { it.id.value }
                (stationsById[route.stationFrom]?.name?.value ?: route.stationFrom.toString()) to
                    (stationsById[route.stationTo]?.name?.value ?: route.stationTo.toString())
            } else {
                null to null
            }

            orderRepository.delete(context.orderId)

            DeleteOutcome(
                order = existingOrder,
                user = user,
                stationFromName = fromName,
                stationToName = toName,
            )
        }

        if (txResult is Result) {
            return txResult
        }

        val outcome = txResult as DeleteOutcome
        outcome.user?.let { user ->
            emailNotificationService.sendOrderDeleted(
                user = user,
                order = outcome.order,
                stationFromName = outcome.stationFromName,
                stationToName = outcome.stationToName,
            )
        }

        return Result.Success
    }
}
