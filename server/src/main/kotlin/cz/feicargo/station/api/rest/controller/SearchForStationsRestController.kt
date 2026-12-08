package cz.feicargo.station.api.rest.controller

import cz.feicargo.commons.controller.rest.RestController
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.station.api.rest.dto.response.PaginatedStationResponseDTO
import cz.feicargo.station.api.rest.dto.toDTO
import cz.feicargo.station.usecase.SearchForStationsUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond

class SearchForStationsRestController(
    private val useCase: SearchForStationsUseCase,
) : RestController<SearchForStationsRestController.Context> {
    data class Context(
        override val call: ApplicationCall,
        val query: String?,
        val pageRequest: PageRequest,
    ) : RestController.Context

    override suspend fun invoke(ctx: Context) {
        val page = useCase(SearchForStationsUseCase.Context(ctx.query, ctx.pageRequest)).page

        ctx.call.respond(
            HttpStatusCode.OK,
            PaginatedStationResponseDTO(
                items = page.items.map { it.toDTO() },
                page = page.request.page,
                size = page.request.size,
                totalCount = page.totalCount,
                totalPages = page.totalPages,
            ),
        )
    }
}
