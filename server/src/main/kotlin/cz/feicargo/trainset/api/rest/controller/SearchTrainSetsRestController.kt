package cz.feicargo.trainset.api.rest.controller

import cz.feicargo.commons.controller.rest.RestController
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.commons.usecase.Include
import cz.feicargo.station.api.rest.dto.toDTO
import cz.feicargo.trainset.api.rest.dto.response.PaginatedTrainSetResponseDTO
import cz.feicargo.trainset.api.rest.dto.response.TrainSetExtendDTO
import cz.feicargo.trainset.api.rest.dto.toDTO
import cz.feicargo.trainset.usecase.SearchTrainSetsUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond

class SearchTrainSetsRestController(
    private val useCase: SearchTrainSetsUseCase,
) : RestController<SearchTrainSetsRestController.Context> {
    data class Context(
        override val call: ApplicationCall,
        val pageRequest: PageRequest,
        val includes: Set<Include>,
    ) : RestController.Context

    override suspend fun invoke(ctx: Context) {
        val result = useCase(SearchTrainSetsUseCase.Context(ctx.pageRequest, ctx.includes))
        val page = result.page

        ctx.call.respond(
            HttpStatusCode.OK,
            PaginatedTrainSetResponseDTO(
                items = page.items.map { it.toDTO() },
                extend = result.stations?.let { stations -> TrainSetExtendDTO(stations = stations.map { it.toDTO() }) },
                page = page.request.page,
                size = page.request.size,
                totalCount = page.totalCount,
                totalPages = page.totalPages,
            ),
        )
    }
}
