package cz.feicargo.station.usecase

import cz.feicargo.commons.page.Page
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository

class SearchForStationsUseCase(
    private val stationRepository: StationRepository,
    private val transactionManager: TransactionManager,
) : UseCase<SearchForStationsUseCase.Context, SearchForStationsUseCase.Result> {
    data class Context(
        val fulltextSearchValue: String?,
        val pageRequest: PageRequest,
    ) : UseCase.Context

    data class Result(
        val page: Page<Station>,
    ) : UseCase.Result

    override suspend fun invoke(context: Context): Result {
        val page =
            transactionManager.newTransaction {
                stationRepository.search(context.fulltextSearchValue, context.pageRequest)
            }
        return Result(page)
    }
}
