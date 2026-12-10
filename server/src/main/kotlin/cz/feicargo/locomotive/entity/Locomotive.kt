package cz.feicargo.locomotive.entity

import cz.feicargo.commons.entity.Entity

data class Locomotive(
    val id: Id,
    val name: Name,
    val maxTowingWeight: Weight,
    val maxSpeed: Speed,
    val fixedRentPrice: Price,
) : Entity {
    @JvmInline
    value class Id(
        val value: Long,
    )

    @JvmInline
    value class Name(
        val value: String,
    )

    @JvmInline
    value class Weight(
        val value: Double,
    )

    @JvmInline
    value class Speed(
        val value: Double,
    )

    @JvmInline
    value class Price(
        val value: Double,
    )
}
