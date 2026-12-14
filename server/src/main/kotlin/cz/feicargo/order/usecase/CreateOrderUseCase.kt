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
import java.math.BigDecimal
import kotlin.uuid.Uuid

class CreateOrderUseCase(
    private val orderRepository: OrderRepository,
    private val orderCalculationService: OrderCalculationService,
    private val userRepository: UserRepository,
    private val stationRepository: StationRepository,
    private val emailNotificationService: EmailNotificationService,
    private val transactionManager: TransactionManager,
) : UseCase<CreateOrderUseCase.Context, CreateOrderUseCase.Result> {
    data class Context(
        val userId: Uuid,
        val input: OrderInput,
    ) : UseCase.Context

    data class Result(
        val order: Order,
        val routeLengthKm: Double,
    ) : UseCase.Result

    override suspend fun invoke(context: Context): Result {
        val input = context.input
        input.validate()

        val calculation = orderCalculationService.calculate(input)
        val orderId = Uuid.random()
        val newOrder =
            Order(
                id = Order.Id(orderId),
                userId = context.userId,
                trainSetId = null,
                name = input.name,
                status = OrderStatus.IN_QUEUE,
                code = "ORD-${orderId.toString().substring(0, 8).uppercase()}",
                totalPrice = BigDecimal.ZERO,
                locomotivePrice = BigDecimal.ZERO,
                loadDate = null,
                unloadDate = null,
                preferredDeparture = input.preferredDeparture,
                preferredArrival = input.preferredArrival,
                route = null,
                cargo = null,
            ).withInput(input, calculation)

        val stationFrom = Station.Id(input.stationFrom)
        val stationTo = Station.Id(input.stationTo)

        val (createdOrder, user, stations) =
            transactionManager.newTransaction {
                Triple(
                    orderRepository.create(newOrder),
                    userRepository.select(listOf(User.Id(context.userId))).firstOrNull(),
                    stationRepository.selectByIds(listOf(stationFrom, stationTo)).associateBy { it.id },
                )
            }

        user?.let {
            emailNotificationService.sendOrderCreated(
                user = it,
                order = createdOrder,
                stationFromName = stations[stationFrom]?.name?.value ?: input.stationFrom.toString(),
                stationToName = stations[stationTo]?.name?.value ?: input.stationTo.toString(),
                routeLengthKm = calculation.routeLengthKm,
            )
        }

        return Result(createdOrder, calculation.routeLengthKm)
    }
}
