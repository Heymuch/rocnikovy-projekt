package cz.feicargo.order.api.rest.controller

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.commons.controller.rest.RestController
import cz.feicargo.commons.usecase.Include
import cz.feicargo.order.api.rest.dto.request.OrderCalculateRequestDTO
import cz.feicargo.order.api.rest.dto.response.toResponseDTO
import cz.feicargo.order.usecase.CalculateOrderUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import kotlin.uuid.Uuid

class CalculateOrderRestController(
    private val useCase: CalculateOrderUseCase,
) : RestController<CalculateOrderRestController.Context> {
    data class Context(
        override val call: ApplicationCall,
        val includes: Set<Include>,
    ) : RestController.Context

    override suspend fun invoke(ctx: Context) {
        val request = ctx.call.receive<OrderCalculateRequestDTO>()

        val result =
            useCase(
                CalculateOrderUseCase.Context(
                    stationFrom = Uuid.parse(request.stationFrom),
                    stationTo = Uuid.parse(request.stationTo),
                    cargoTypeId = CargoType.Id(request.cargoTypeId),
                    volume = request.volume,
                    weight = request.weight,
                    includes = ctx.includes,
                ),
            )

        ctx.call.respond(HttpStatusCode.OK, result.calculation.toResponseDTO(result.railwayNodes))
    }
}
