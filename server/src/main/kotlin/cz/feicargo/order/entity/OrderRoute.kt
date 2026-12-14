package cz.feicargo.order.entity

import cz.feicargo.commons.entity.Entity
import cz.feicargo.station.entity.Station
import kotlin.uuid.Uuid

data class OrderRoute(
    val id: Id,
    val orderId: Uuid,
    val stationFrom: Station.Id,
    val stationTo: Station.Id,
    val route: List<Uuid> = emptyList(),
) : Entity {
    @JvmInline value class Id(
        val value: Uuid,
    )
}
