package cz.feicargo.locomotive.api.rest.dto

import cz.feicargo.locomotive.entity.Locomotive
import kotlinx.serialization.Serializable

@Serializable
data class LocomotiveDTO(
    val id: Long,
    val name: String,
    val maxTowingWeight: Double,
    val maxSpeed: Double,
    val fixedRentPrice: Double,
)

fun Locomotive.toDTO() =
    LocomotiveDTO(
        id = this.id.value,
        name = this.name.value,
        maxTowingWeight = this.maxTowingWeight.value,
        maxSpeed = this.maxSpeed.value,
        fixedRentPrice = this.fixedRentPrice.value,
    )
