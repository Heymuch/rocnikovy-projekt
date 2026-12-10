package cz.feicargo.trainset.usecase

import cz.feicargo.commons.page.Page
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.Include
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.TrainSetRepository

class SearchTrainSetsUseCase(
    private val repository: TrainSetRepository,
    private val stationRepository: StationRepository,
    private val transactionManager: TransactionManager,
) : UseCase<SearchTrainSetsUseCase.Context, SearchTrainSetsUseCase.Result> {
    data class Context(
        val pageRequest: PageRequest,
        val includes: Set<Include>,
    ) : UseCase.Context

    data class Result(
        val page: Page<TrainSet>,
        // null = stanice nebyly požadovány
        val stations: List<Station>?,
    ) : UseCase.Result

    override suspend fun invoke(context: Context): Result =
        transactionManager.newTransaction {
            val (trainSets, totalCount) = repository.search(context.pageRequest.page, context.pageRequest.size)

            val stations =
                if (Include.STATION in context.includes && trainSets.isNotEmpty()) {
                    val stationIds = trainSets.flatMap { listOf(it.stationFrom, it.stationTo) }.distinct()
                    stationRepository.selectByIds(stationIds.map { Station.Id(it) })
                } else {
                    null
                }

            Result(Page(trainSets, context.pageRequest, totalCount), stations)
        }
}
