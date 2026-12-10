package cz.feicargo.order.usecase

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.station.entity.StationNames
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.station.persistence.selectNames
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import java.time.Instant
import kotlin.uuid.Uuid

/**
 * Zruší objednávku čekající ve frontě. Objednávka se nemaže – přejde do stavu
 * [OrderStatus.CANCELLED], takže zůstane v přehledech i s historií stavů.
 */
class CancelOrderUseCase(
    private val orderRepository: OrderRepository,
    private val userRepository: UserRepository,
    private val stationRepository: StationRepository,
    private val emailNotificationService: EmailNotificationService,
    private val transactionManager: TransactionManager,
) : UseCase<CancelOrderUseCase.Context, CancelOrderUseCase.Result> {
    data class Context(
        val orderId: Uuid,
        val userId: Uuid,
        val isAdmin: Boolean,
    ) : UseCase.Context

    sealed interface Result : UseCase.Result {
        data class Success(
            val order: Order,
        ) : Result

        data object NotFound : Result

        data object Forbidden : Result

        data class InvalidStatus(
            val currentStatus: OrderStatus,
        ) : Result
    }

    private sealed interface Outcome {
        data class Rejected(
            val result: Result,
        ) : Outcome

        data class Cancelled(
            val order: Order,
            val user: User?,
            val stationNames: StationNames,
        ) : Outcome
    }

    override suspend fun invoke(context: Context): Result {
        val outcome =
            transactionManager.newTransaction {
                val order =
                    orderRepository.findById(context.orderId, forUpdate = true)
                        ?: return@newTransaction Outcome.Rejected(Result.NotFound)

                if (!context.isAdmin && order.userId != context.userId) {
                    return@newTransaction Outcome.Rejected(Result.Forbidden)
                }
                if (order.status != OrderStatus.IN_QUEUE) {
                    return@newTransaction Outcome.Rejected(Result.InvalidStatus(order.status))
                }

                orderRepository.updateStatus(order.id.value, OrderStatus.CANCELLED, Instant.now())

                Outcome.Cancelled(
                    order = order.copy(status = OrderStatus.CANCELLED),
                    user = userRepository.select(listOf(User.Id(order.userId))).firstOrNull(),
                    stationNames =
                        stationRepository.selectNames(
                            listOfNotNull(order.route?.stationFrom, order.route?.stationTo),
                        ),
                )
            }

        return when (outcome) {
            is Outcome.Rejected -> outcome.result
            is Outcome.Cancelled -> {
                val route = outcome.order.route
                outcome.user?.let { user ->
                    emailNotificationService.sendOrderCancelled(
                        user = user,
                        order = outcome.order,
                        stationFromName = route?.let { outcome.stationNames[it.stationFrom] },
                        stationToName = route?.let { outcome.stationNames[it.stationTo] },
                    )
                }
                Result.Success(outcome.order)
            }
        }
    }
}
