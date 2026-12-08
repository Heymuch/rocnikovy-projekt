package cz.feicargo.order.usecase

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.order.api.rest.dto.request.OrderUpdateRequestDTO
import cz.feicargo.order.api.rest.dto.response.OrderDetailResponseDTO
import cz.feicargo.order.api.rest.dto.toDTO
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderCargo
import cz.feicargo.order.entity.OrderRoute
import cz.feicargo.order.entity.OrderStatus
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.order.service.OrderCalculationService
import cz.feicargo.order.validation.OrderValidator
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import java.time.Instant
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
        val requestDTO: OrderUpdateRequestDTO,
    ) : UseCase.Context

    sealed interface Result : UseCase.Result {
        data class Success(val detail: OrderDetailResponseDTO) : Result
        data object NotFound : Result
        data object Forbidden : Result
        data class InvalidStatus(val currentStatus: OrderStatus) : Result
    }

    private data class UpdateOutcome(
        val order: Order,
        val user: User?,
        val stationFromName: String,
        val stationToName: String,
    )

    override suspend fun invoke(context: Context): Result {
        val request = context.requestDTO

        val preferredDeparture = Instant.parse(request.preferredDeparture)
        val preferredArrival = Instant.parse(request.preferredArrival)

        val stationFrom = Uuid.parse(request.route.stationFrom)
        val stationTo = Uuid.parse(request.route.stationTo)

        val existingOrder = transactionManager.newTransaction {
            orderRepository.findById(context.orderId)
        } ?: return Result.NotFound

        if (!context.isAdmin && existingOrder.userId != context.userId) {
            return Result.Forbidden
        }

        if (existingOrder.status != OrderStatus.IN_QUEUE) {
            return Result.InvalidStatus(existingOrder.status)
        }

        // Validace až po načtení objednávky: původní odjezd smí zůstat zachovaný,
        // i když je blíž než 7 dní – nesmí se jen posunout dřív.
        OrderValidator.validateOrderDetails(
            name = request.name,
            preferredDeparture = preferredDeparture,
            preferredArrival = preferredArrival,
            originalDeparture = existingOrder.preferredDeparture,
        )

        val calculation = orderCalculationService.calculate(
            stationFrom = stationFrom,
            stationTo = stationTo,
            cargoTypeId = request.cargo.cargoTypeId,
            volume = request.cargo.volume,
            weight = request.cargo.weight,
        )

        val updatedOrder = existingOrder.copy(
            name = request.name.trim(),
            totalPrice = calculation.totalPrice,
            locomotivePrice = calculation.maxLocomotivePrice,
            preferredDeparture = preferredDeparture,
            preferredArrival = preferredArrival,
            route = OrderRoute(
                id = existingOrder.route?.id ?: OrderRoute.Id(Uuid.random()),
                orderId = existingOrder.id.value,
                stationFrom = stationFrom,
                stationTo = stationTo,
                route = calculation.routeNodes,
            ),
            cargo = OrderCargo(
                id = existingOrder.cargo?.id ?: OrderCargo.Id(Uuid.random()),
                orderId = existingOrder.id.value,
                cargoTypeId = calculation.cargoType.id.value,
                volume = request.cargo.volume,
                weight = request.cargo.weight,
                wagonId = calculation.wagon.id.value,
                wagonCount = calculation.wagonCount,
            ),
        )

        val txResult = transactionManager.newTransaction {
            val lockedOrder = orderRepository.findById(context.orderId, forUpdate = true)
                ?: return@newTransaction Result.NotFound

            if (lockedOrder.status != OrderStatus.IN_QUEUE) {
                return@newTransaction Result.InvalidStatus(lockedOrder.status)
            }

            val savedOrder = orderRepository.update(updatedOrder)
            val user = userRepository.select(listOf(User.Id(savedOrder.userId))).firstOrNull()
            val stationsById = stationRepository
                .selectByIds(listOf(Station.Id(stationFrom), Station.Id(stationTo)))
                .associateBy { it.id.value }

            UpdateOutcome(
                order = savedOrder,
                user = user,
                stationFromName = stationsById[stationFrom]?.name?.value ?: stationFrom.toString(),
                stationToName = stationsById[stationTo]?.name?.value ?: stationTo.toString(),
            )
        }

        if (txResult is Result) {
            return txResult
        }

        val outcome = txResult as UpdateOutcome
        outcome.user?.let { user ->
            emailNotificationService.sendOrderUpdated(
                user = user,
                order = outcome.order,
                stationFromName = outcome.stationFromName,
                stationToName = outcome.stationToName,
                routeLengthKm = calculation.routeLengthKm,
            )
        }

        return Result.Success(
            OrderDetailResponseDTO(
                order = outcome.order.toDTO(),
                routeLengthKm = calculation.routeLengthKm,
                extend = null,
            ),
        )
    }
}
