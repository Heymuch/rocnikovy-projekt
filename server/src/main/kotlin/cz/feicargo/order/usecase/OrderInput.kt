package cz.feicargo.order.usecase

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderCargo
import cz.feicargo.order.entity.OrderRoute
import cz.feicargo.order.service.OrderCalculationResult
import cz.feicargo.order.service.OrderCalculationService
import cz.feicargo.order.validation.OrderValidator
import cz.feicargo.station.entity.Station
import java.time.Instant
import kotlin.uuid.Uuid

/** Údaje objednávky zadané zákazníkem (vytvoření i úprava), nezávislé na formátu API. */
data class OrderInput(
    val name: String,
    val preferredDeparture: Instant,
    val preferredArrival: Instant,
    val stationFrom: Uuid,
    val stationTo: Uuid,
    val cargoTypeId: Long,
    val volume: Double,
    val weight: Double,
) {
    /**
     * @param originalDeparture při úpravě dosavadní preferovaný odjezd objednávky (viz [OrderValidator])
     * @throws IllegalArgumentException při neplatném názvu nebo termínech
     */
    fun validate(originalDeparture: Instant? = null) {
        OrderValidator.validateOrderDetails(
            name = name,
            preferredDeparture = preferredDeparture,
            preferredArrival = preferredArrival,
            originalDeparture = originalDeparture,
        )
    }
}

internal suspend fun OrderCalculationService.calculate(input: OrderInput): OrderCalculationResult =
    calculate(
        stationFrom = input.stationFrom,
        stationTo = input.stationTo,
        cargoTypeId = CargoType.Id(input.cargoTypeId),
        volume = input.volume,
        weight = input.weight,
    )

/**
 * Přenese do objednávky údaje ze vstupu a z výpočtu (název, termíny, trasa, náklad, cena).
 * Existující ID trasy a nákladu zůstanou zachovány.
 */
internal fun Order.withInput(
    input: OrderInput,
    calculation: OrderCalculationResult,
): Order =
    copy(
        name = input.name.trim(),
        totalPrice = calculation.totalPrice,
        locomotivePrice = calculation.maxLocomotivePrice,
        preferredDeparture = input.preferredDeparture,
        preferredArrival = input.preferredArrival,
        route =
            OrderRoute(
                id = route?.id ?: OrderRoute.Id(Uuid.random()),
                orderId = id.value,
                stationFrom = Station.Id(input.stationFrom),
                stationTo = Station.Id(input.stationTo),
                route = calculation.routeNodes,
            ),
        cargo =
            OrderCargo(
                id = cargo?.id ?: OrderCargo.Id(Uuid.random()),
                orderId = id.value,
                cargoTypeId = calculation.cargoType.id.value,
                volume = input.volume,
                weight = input.weight,
                wagonId = calculation.wagon.id.value,
                wagonCount = calculation.wagonCount,
            ),
    )
