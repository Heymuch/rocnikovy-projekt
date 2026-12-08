package cz.feicargo.order.api.rest.dto.request

import cz.feicargo.order.usecase.OrderInput
import kotlinx.serialization.Serializable
import java.time.Instant
import kotlin.uuid.Uuid

@Serializable
data class OrderCargoRequestDTO(
    val cargoTypeId: Long,
    val volume: Double,
    val weight: Double,
)

@Serializable
data class OrderRouteRequestDTO(
    val stationFrom: String,
    val stationTo: String,
)

/** Tělo požadavku pro vytvoření i úpravu objednávky. */
@Serializable
data class OrderRequestDTO(
    val name: String,
    val preferredDeparture: String,
    val preferredArrival: String,
    val route: OrderRouteRequestDTO,
    val cargo: OrderCargoRequestDTO,
)

// Neplatné datum nebo UUID vyhodí výjimku, kterou StatusPages převede na 400
fun OrderRequestDTO.toInput() =
    OrderInput(
        name = name,
        preferredDeparture = Instant.parse(preferredDeparture),
        preferredArrival = Instant.parse(preferredArrival),
        stationFrom = Uuid.parse(route.stationFrom),
        stationTo = Uuid.parse(route.stationTo),
        cargoTypeId = cargo.cargoTypeId,
        volume = cargo.volume,
        weight = cargo.weight,
    )
