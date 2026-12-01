package cz.feicargo.trainset.service

data class TrainAssemblyResult(
    val createdTrainSetsCount: Int,
    val assignedOrdersCount: Int,
    val createdTrainSetCodes: List<String>,
    val unfulfillableOrdersCount: Int = 0, // objednávky, které už nejde stihnout (např. po výpadku aplikace)
)

interface TrainAssemblyService {
    suspend fun assembleTrains(): TrainAssemblyResult
}
