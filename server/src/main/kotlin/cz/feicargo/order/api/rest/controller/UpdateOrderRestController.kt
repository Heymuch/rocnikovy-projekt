package cz.feicargo.order.api.rest.controller

import cz.feicargo.commons.controller.rest.RestController
import cz.feicargo.order.api.rest.dto.request.OrderRequestDTO
import cz.feicargo.order.api.rest.dto.request.toInput
import cz.feicargo.order.api.rest.dto.response.OrderDetailResponseDTO
import cz.feicargo.order.api.rest.dto.toDTO
import cz.feicargo.order.usecase.UpdateOrderUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import kotlin.uuid.Uuid

class UpdateOrderRestController(
    private val useCase: UpdateOrderUseCase,
) : RestController<UpdateOrderRestController.Context> {

    data class Context(
        override val call: ApplicationCall,
        val orderId: Uuid,
        val userId: Uuid,
        val isAdmin: Boolean,
    ) : RestController.Context

    override suspend fun invoke(ctx: Context) {
        val input = ctx.call.receive<OrderRequestDTO>().toInput()

        when (val result = useCase(UpdateOrderUseCase.Context(ctx.orderId, ctx.userId, ctx.isAdmin, input))) {
            is UpdateOrderUseCase.Result.Success ->
                ctx.call.respond(
                    HttpStatusCode.OK,
                    OrderDetailResponseDTO(order = result.order.toDTO(), routeLengthKm = result.routeLengthKm),
                )

            is UpdateOrderUseCase.Result.NotFound ->
                ctx.call.respond(HttpStatusCode.NotFound, "Order not found.")

            is UpdateOrderUseCase.Result.Forbidden ->
                ctx.call.respond(HttpStatusCode.Forbidden, "You do not have permission to update this order.")

            is UpdateOrderUseCase.Result.InvalidStatus ->
                ctx.call.respond(
                    HttpStatusCode.Conflict,
                    "Only orders in IN_QUEUE status can be updated (current status: ${result.currentStatus}).",
                )
        }
    }
}
