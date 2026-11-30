package cz.feicargo.locomotive.entity

import cz.feicargo.commons.entity.Entity

data class Locomotive(
    val id: Id,
    val name: String,
    val maxTowingWeight: Double,
    val maxSpeed: Double,
    val fixedRentPrice: Double,
) : Entity {
    @JvmInline value class Id(
        val value: Long,
    )
}
