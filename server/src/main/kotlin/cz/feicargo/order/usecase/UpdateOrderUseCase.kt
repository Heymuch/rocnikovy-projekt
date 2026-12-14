package cz.feicargo.order.usecase

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.order.service.OrderCalculationService
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import kotlin.uuid.Uuid

class UpdateOrderUseCase(
    private val orderRepository: OrderRepository,
    private val orderCalculationService: OrderCalculationService,
    private val userRepository: UserRepository,
    private val stationRepository: StationRepository,
    private val emailNotificationService: EmailNotificationService,
    private val transactionManager: TransactionManager,
) : UseCase<UpdateOrderUseCase.Context, UpdateOrderUseCase.Result> {
    data class Context(
        val orderId: Uuid,
        val userId: Uuid,
        val isAdmin: Boolean,
        val input: OrderInput,
    ) : UseCase.Context

    sealed interface Result : UseCase.Result {
        data class Success(
            val order: Order,
            val routeLengthKm: Double,
        ) : Result

        data object NotFound : Result

        data object Forbidden : Result

        data class InvalidStatus(
            val currentStatus: OrderStatus,
        ) : Result
    }

    // Výsledek transakce: buď zamítnutí, nebo uložená objednávka s daty pro e-mail
    private sealed interface Outcome {
        data class Rejected(
            val result: Result,
        ) : Outcome

        data class Saved(
            val order: Order,
            val user: User?,
            val stations: Map<Station.Id, Station>,
        ) : Outcome
    }

    override suspend fun invoke(context: Context): Result {
        val input = context.input

        // Rychlá kontrola před (pomalým) výpočtem trasy a ceny
        val existingOrder =
            transactionManager.newTransaction {
                orderRepository.findById(context.orderId)
            } ?: return Result.NotFound

        checkAccess(existingOrder, context)?.let { return it }

        // Validace až po načtení objednávky: původní odjezd smí zůstat zachovaný,
        // i když je blíž než 7 dní – nesmí se jen posunout dřív.
        input.validate(originalDeparture = existingOrder.preferredDeparture)

        val calculation = orderCalculationService.calculate(input)

        val outcome =
            transactionManager.newTransaction {
                // Stav se mezitím mohl změnit (např. sestavení vlaků), proto znovu pod zámkem
                val lockedOrder =
                    orderRepository.findById(context.orderId, forUpdate = true)
                        ?: return@newTransaction Outcome.Rejected(Result.NotFound)
                checkAccess(lockedOrder, context)?.let { return@newTransaction Outcome.Rejected(it) }

                val savedOrder = orderRepository.update(lockedOrder.withInput(input, calculation))
                Outcome.Saved(
                    order = savedOrder,
                    user = userRepository.select(listOf(User.Id(savedOrder.userId))).firstOrNull(),
                    stations =
                        stationRepository
                            .selectByIds(listOf(Station.Id(input.stationFrom), Station.Id(input.stationTo)))
                            .associateBy { it.id },
                )
            }

        return when (outcome) {
            is Outcome.Rejected -> outcome.result
            is Outcome.Saved -> {
                outcome.user?.let { user ->
                    emailNotificationService.sendOrderUpdated(
                        user = user,
                        order = outcome.order,
                        stationFromName =
                            outcome.stations[Station.Id(input.stationFrom)]?.name?.value ?: input.stationFrom.toString(),
                        stationToName =
                            outcome.stations[Station.Id(input.stationTo)]?.name?.value ?: input.stationTo.toString(),
                        routeLengthKm = calculation.routeLengthKm,
                    )
                }
                Result.Success(outcome.order, calculation.routeLengthKm)
            }
        }
    }

    private fun checkAccess(
        order: Order,
        context: Context,
    ): Result? =
        when {
            !context.isAdmin && order.userId != context.userId -> Result.Forbidden
            order.status != OrderStatus.IN_QUEUE -> Result.InvalidStatus(order.status)
            else -> null
        }
}
