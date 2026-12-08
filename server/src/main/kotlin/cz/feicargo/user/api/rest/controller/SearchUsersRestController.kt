package cz.feicargo.user.api.rest.controller

import cz.feicargo.commons.controller.rest.RestController
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.user.api.rest.dto.response.PaginatedUserResponseDTO
import cz.feicargo.user.api.rest.dto.response.toDTO
import cz.feicargo.user.usecase.SearchUsersUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import kotlin.uuid.Uuid

class SearchUsersRestController(
    private val useCase: SearchUsersUseCase,
) : RestController<SearchUsersRestController.Context> {

    data class Context(
        override val call: ApplicationCall,
        val pageRequest: PageRequest,
        val currentUserId: Uuid,
    ) : RestController.Context

    override suspend fun invoke(ctx: Context) {
        val page = useCase(SearchUsersUseCase.Context(ctx.pageRequest, ctx.currentUserId)).page

        ctx.call.respond(
            HttpStatusCode.OK,
            PaginatedUserResponseDTO(
                items = page.items.map { it.toDTO() },
                page = page.request.page,
                size = page.request.size,
                totalCount = page.totalCount,
                totalPages = page.totalPages,
            ),
        )
    }
}
