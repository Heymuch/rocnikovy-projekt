package cz.feicargo.order.api.rest.dto.response

import cz.feicargo.cargotype.api.rest.dto.CargoTypeDTO
import cz.feicargo.cargotype.api.rest.dto.toDTO
import cz.feicargo.order.service.OrderCalculationResult
import cz.feicargo.route.api.rest.dto.RailwayNodeDTO
import cz.feicargo.route.api.rest.dto.toDTO
import cz.feicargo.route.entity.RailwayNode
import cz.feicargo.wagon.api.rest.dto.WagonDTO
import cz.feicargo.wagon.api.rest.dto.toDTO
import kotlinx.serialization.Serializable

@Serializable
data class OrderPriceBreakdownDTO(
    val wagonFixedPrice: Double,
    val wagonDistancePrice: Double,
    val wagonsTotalPrice: Double,
    val energyPrice: Double,
    val maxLocomotivePrice: Double,
)

@Serializable
data class RemainingWagonCapacityDTO(
    val weight: Double,
    val volume: Double,
)

@Serializable
data class OrderCalculateExtendDTO(
    val railwayNodes: List<RailwayNodeDTO>? = null,
)

@Serializable
data class OrderCalculateResponseDTO(
    val totalPrice: Double,
    val priceBreakdown: OrderPriceBreakdownDTO,
    val routeLengthKm: Double,
    val wagonCount: Int,
    val remainingWagonCapacity: RemainingWagonCapacityDTO,
    val wagon: WagonDTO,
    val cargoType: CargoTypeDTO,
    val route: List<String>,
    val extend: OrderCalculateExtendDTO? = null,
)

fun OrderCalculationResult.toResponseDTO(railwayNodes: List<RailwayNode>?) =
    OrderCalculateResponseDTO(
        totalPrice = totalPrice.toDouble(),
        priceBreakdown =
            OrderPriceBreakdownDTO(
                wagonFixedPrice = wagonFixedPrice.toDouble(),
                wagonDistancePrice = wagonDistancePrice.toDouble(),
                wagonsTotalPrice = wagonsTotalPrice.toDouble(),
                energyPrice = energyPrice.toDouble(),
                maxLocomotivePrice = maxLocomotivePrice.toDouble(),
            ),
        routeLengthKm = routeLengthKm,
        wagonCount = wagonCount,
        remainingWagonCapacity =
            RemainingWagonCapacityDTO(
                weight = remainingWeightCapacity,
                volume = remainingVolumeCapacity,
            ),
        wagon = wagon.toDTO(),
        cargoType = cargoType.toDTO(),
        route = routeNodes.map { it.toString() },
        extend = railwayNodes?.let { nodes -> OrderCalculateExtendDTO(railwayNodes = nodes.map { it.toDTO() }) },
    )
