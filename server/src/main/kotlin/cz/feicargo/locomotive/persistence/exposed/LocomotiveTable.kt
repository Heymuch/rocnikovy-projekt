package cz.feicargo.locomotive.persistence.exposed

import cz.feicargo.locomotive.entity.Locomotive
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable

object LocomotiveTable : LongIdTable("locomotives") {
    val name = text("name")
    val maxTowingWeight = double("max_towing_weight")
    val maxSpeed = double("max_speed")
    val fixedRentPrice = double("fixed_rent_price")
}

fun ResultRow.toLocomotive() =
    Locomotive(
        id = this[LocomotiveTable.id].value.let(Locomotive::Id),
        name = this[LocomotiveTable.name].let(Locomotive::Name),
        maxTowingWeight = this[LocomotiveTable.maxTowingWeight].let(Locomotive::Weight),
        maxSpeed = this[LocomotiveTable.maxSpeed].let(Locomotive::Speed),
        fixedRentPrice = this[LocomotiveTable.fixedRentPrice].let(Locomotive::Price),
    )
