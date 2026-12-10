package cz.feicargo.trainset.usecase

import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.trainset.service.TrainAssemblyResult
import cz.feicargo.trainset.service.TrainAssemblyService

class AssembleTrainSetsUseCase(
    private val trainAssemblyService: TrainAssemblyService,
) : UseCase<AssembleTrainSetsUseCase.Context, AssembleTrainSetsUseCase.Result> {
    class Context : UseCase.Context

    data class Result(
        val assemblyResult: TrainAssemblyResult,
    ) : UseCase.Result

    override suspend fun invoke(context: Context): Result = Result(trainAssemblyService.assembleTrains())
}
