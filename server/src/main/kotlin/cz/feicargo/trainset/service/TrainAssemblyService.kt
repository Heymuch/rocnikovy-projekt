package cz.feicargo.trainset.service

data class TrainAssemblyResult(
    val createdTrainSetsCount: Int,
    val assignedOrdersCount: Int,
    val createdTrainSetCodes: List<String>,
    val unfulfillableOrdersCount: Int = 0, // objednávky převedené do stavu EXPIRED (nelze je splnit)
)

interface TrainAssemblyService {
    suspend fun assembleTrains(): TrainAssemblyResult
}
