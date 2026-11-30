package cz.feicargo.trainset.service

data class TrainAssemblyResult(
    val createdTrainSetsCount: Int,
    val assignedOrdersCount: Int,
    val createdTrainSetCodes: List<String>,
)

interface TrainAssemblyService {
    suspend fun assembleTrains(): TrainAssemblyResult
}
