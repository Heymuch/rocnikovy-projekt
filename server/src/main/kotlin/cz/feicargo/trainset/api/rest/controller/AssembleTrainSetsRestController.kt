package cz.feicargo.trainset.api.rest.controller

import cz.feicargo.commons.controller.rest.RestController
import cz.feicargo.trainset.api.rest.dto.response.AssembleTrainSetsResponseDTO
import cz.feicargo.trainset.usecase.AssembleTrainSetsUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond

class AssembleTrainSetsRestController(
    private val useCase: AssembleTrainSetsUseCase,
) : RestController<AssembleTrainSetsRestController.Context> {
    data class Context(
        override val call: ApplicationCall,
    ) : RestController.Context

    override suspend fun invoke(ctx: Context) {
        val result = useCase.invoke(AssembleTrainSetsUseCase.Context()).assemblyResult
        ctx.call.respond(
            HttpStatusCode.OK,
            AssembleTrainSetsResponseDTO(
                createdTrainSetsCount = result.createdTrainSetsCount,
                assignedOrdersCount = result.assignedOrdersCount,
                createdTrainSetCodes = result.createdTrainSetCodes,
            ),
        )
    }
}
