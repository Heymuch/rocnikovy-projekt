package cz.feicargo.trainset.api.rest.dto.response

import cz.feicargo.cargotype.api.rest.dto.CargoTypeDTO
import cz.feicargo.cargotype.api.rest.dto.toDTO
import cz.feicargo.locomotive.api.rest.dto.LocomotiveDTO
import cz.feicargo.locomotive.api.rest.dto.toDTO
import cz.feicargo.order.api.rest.dto.OrderDTO
import cz.feicargo.order.api.rest.dto.toDTO
import cz.feicargo.route.api.rest.dto.RailwayNodeDTO
import cz.feicargo.route.api.rest.dto.toDTO
import cz.feicargo.station.api.rest.dto.StationDTO
import cz.feicargo.station.api.rest.dto.toDTO
import cz.feicargo.trainset.usecase.TrainSetDetail
import cz.feicargo.trainset.usecase.TrainSetRelations
import cz.feicargo.user.api.rest.dto.UserDTO
import cz.feicargo.user.api.rest.dto.toDTO
import cz.feicargo.wagon.api.rest.dto.WagonDTO
import cz.feicargo.wagon.api.rest.dto.toDTO
import kotlinx.serialization.Serializable

@Serializable
data class TrainSetOrderDetailDTO(
    val order: OrderDTO,
    val user: UserDTO,
)

@Serializable
data class TrainSetDetailExtendDTO(
    val stations: List<StationDTO>? = null,
    val locomotives: List<LocomotiveDTO>? = null,
    val wagons: List<WagonDTO>? = null,
    val cargoTypes: List<CargoTypeDTO>? = null,
    val railwayNodes: List<RailwayNodeDTO>? = null,
)

@Serializable
data class TrainSetDetailResponseDTO(
    val id: String,
    val code: String,
    val stationFromId: String?,
    val stationToId: String?,
    val departureDate: String,
    val arrivalDate: String,
    val expirationDate: String,
    val totalWagons: Int,
    val totalPrice: Double,
    val routeLengthKm: Double,
    val route: List<String>,
    val orders: List<TrainSetOrderDetailDTO>,
    val extend: TrainSetDetailExtendDTO? = null,
)

fun TrainSetRelations.toDTO() =
    TrainSetDetailExtendDTO(
        stations = stations?.map { it.toDTO() },
        locomotives = locomotives?.map { it.toDTO() },
        wagons = wagons?.map { it.toDTO() },
        cargoTypes = cargoTypes?.map { it.toDTO() },
        railwayNodes = railwayNodes?.map { it.toDTO() },
    )

fun TrainSetDetail.toDTO() =
    TrainSetDetailResponseDTO(
        id = trainSet.id.value.toString(),
        code = trainSet.code,
        stationFromId = trainSet.stationFrom.toString(),
        stationToId = trainSet.stationTo.toString(),
        departureDate = trainSet.departureDate.toString(),
        arrivalDate = trainSet.arrivalDate.toString(),
        expirationDate = trainSet.expirationDate.toString(),
        totalWagons = totalWagons,
        totalPrice = totalPrice.toDouble(),
        routeLengthKm = routeLengthKm,
        route = route.map { it.toString() },
        orders =
            orders.map { order ->
                TrainSetOrderDetailDTO(
                    order = order.toDTO(),
                    user =
                        usersById[order.userId]?.toDTO()
                            ?: error("User ${order.userId} of order ${order.code} not found."),
                )
            },
        extend = relations?.toDTO(),
    )
