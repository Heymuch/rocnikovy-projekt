package cz.feicargo.order.api.rest.controller

import cz.feicargo.commons.controller.rest.RestController
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.commons.usecase.Include
import cz.feicargo.order.api.rest.dto.response.PaginatedOrderResponseDTO
import cz.feicargo.order.api.rest.dto.response.toExtendDTO
import cz.feicargo.order.api.rest.dto.toDTO
import cz.feicargo.order.usecase.SearchOrdersUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import kotlin.uuid.Uuid

class SearchOrdersRestController(
    private val useCase: SearchOrdersUseCase,
) : RestController<SearchOrdersRestController.Context> {
    data class Context(
        override val call: ApplicationCall,
        val pageRequest: PageRequest,
        val userId: Uuid?,
        val includes: Set<Include>,
    ) : RestController.Context

    override suspend fun invoke(ctx: Context) {
        val result = useCase(SearchOrdersUseCase.Context(ctx.pageRequest, ctx.userId, ctx.includes))
        val page = result.page

        ctx.call.respond(
            HttpStatusCode.OK,
            PaginatedOrderResponseDTO(
                items = page.items.map { it.toDTO() },
                extend = result.relations?.toExtendDTO(),
                page = page.request.page,
                size = page.request.size,
                totalCount = page.totalCount,
                totalPages = page.totalPages,
            ),
        )
    }
}
