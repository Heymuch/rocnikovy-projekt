package cz.feicargo.trainset.api.rest.dto.response

import kotlinx.serialization.Serializable

@Serializable
data class AssembleTrainSetsResponseDTO(
    val createdTrainSetsCount: Int,
    val assignedOrdersCount: Int,
    val createdTrainSetCodes: List<String>,
)
