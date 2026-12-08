package cz.feicargo.order.api.rest.controller

import cz.feicargo.commons.controller.rest.RestController
import cz.feicargo.order.usecase.CancelOrderUseCase
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import kotlin.uuid.Uuid

class CancelOrderRestController(
    private val useCase: CancelOrderUseCase,
) : RestController<CancelOrderRestController.Context> {

    data class Context(
        override val call: ApplicationCall,
        val orderId: Uuid,
        val userId: Uuid,
        val isAdmin: Boolean,
    ) : RestController.Context

    override suspend fun invoke(ctx: Context) {
        when (val result = useCase(CancelOrderUseCase.Context(ctx.orderId, ctx.userId, ctx.isAdmin))) {
            is CancelOrderUseCase.Result.Success ->
                ctx.call.respond(HttpStatusCode.NoContent)

            is CancelOrderUseCase.Result.NotFound ->
                ctx.call.respond(HttpStatusCode.NotFound, "Order not found.")

            is CancelOrderUseCase.Result.Forbidden ->
                ctx.call.respond(HttpStatusCode.Forbidden, "You do not have permission to cancel this order.")

            is CancelOrderUseCase.Result.InvalidStatus ->
                ctx.call.respond(
                    HttpStatusCode.Conflict,
                    "Only orders in IN_QUEUE status can be cancelled (current status: ${result.currentStatus}).",
                )
        }
    }
}
