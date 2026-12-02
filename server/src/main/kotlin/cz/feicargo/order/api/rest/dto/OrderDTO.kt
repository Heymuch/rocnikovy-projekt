package cz.feicargo.order.api.rest.dto

import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderStatus
import kotlinx.serialization.Serializable

@Serializable
data class OrderDTO(
    val id: String,
    val userId: String,
    val trainSetId: String?,
    val name: String,
    val status: OrderStatus,
    val code: String,
    val totalPrice: Double,
    val locomotivePrice: Double,
    val loadDate: String?,
    val unloadDate: String?,
    val preferredDeparture: String,
    val preferredArrival: String,
    val route: OrderRouteDTO?,
    val cargo: OrderCargoDTO?,
)

fun Order.toDTO() =
    OrderDTO(
        id = this.id.value.toString(),
        userId = this.userId.toString(),
        trainSetId = this.trainSetId?.toString(),
        name = this.name,
        status = this.status,
        code = this.code,
        totalPrice = this.totalPrice.toDouble(),
        locomotivePrice = this.locomotivePrice.toDouble(),
        loadDate = this.loadDate?.toString(),
        unloadDate = this.unloadDate?.toString(),
        preferredDeparture = this.preferredDeparture.toString(),
        preferredArrival = this.preferredArrival.toString(),
        route = this.route?.toDTO(),
        cargo = this.cargo?.toDTO(),
    )
