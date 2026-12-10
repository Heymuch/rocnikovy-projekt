package cz.feicargo.order.api.rest.route

import cz.feicargo.application.authenticatedUser
import cz.feicargo.application.requireCustomer
import cz.feicargo.commons.controller.rest.INCLUDE_HEADER
import cz.feicargo.commons.controller.rest.requestedIncludes
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.order.api.rest.Orders
import cz.feicargo.order.api.rest.controller.CalculateOrderRestController
import cz.feicargo.order.api.rest.controller.CancelOrderRestController
import cz.feicargo.order.api.rest.controller.CreateOrderRestController
import cz.feicargo.order.api.rest.controller.GetOrderDetailRestController
import cz.feicargo.order.api.rest.controller.SearchOrdersRestController
import cz.feicargo.order.api.rest.controller.UpdateOrderRestController
import cz.feicargo.order.api.rest.dto.request.OrderCalculateRequestDTO
import cz.feicargo.order.api.rest.dto.request.OrderRequestDTO
import io.ktor.http.HttpStatusCode
import io.ktor.openapi.jsonSchema
import io.ktor.server.plugins.di.dependencies
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.resources.put
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.application
import io.ktor.server.routing.openapi.describe
import io.ktor.utils.io.ExperimentalKtorApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalKtorApi::class)
object OrderRoutes {
    object Search {
        fun Route.get() =
            get<Orders.Search> { request ->
                val user = call.authenticatedUser()
                val requestedUserId = request.userId?.takeIf { it.isNotBlank() }?.let { Uuid.parse(it) }

                if (!user.isAdmin && requestedUserId != null && requestedUserId != user.id) {
                    call.respond(HttpStatusCode.Forbidden, "You are not allowed to view orders of another user.")
                    return@get
                }
                val effectiveUserId = if (user.isAdmin) requestedUserId else user.id

                with(application.dependencies.resolve<SearchOrdersRestController>()) {
                    SearchOrdersRestController
                        .Context(
                            call = call,
                            pageRequest = PageRequest(request.page, request.size),
                            userId = effectiveUserId,
                            includes = call.requestedIncludes(),
                        ).use()
                }
            }.describe {
                summary = "Overview for orders with pagination and optional user filter"
                tag("Orders")

                parameters {
                    header(INCLUDE_HEADER) {
                        description = "For example: trainSet,cargoType,station,user"
                    }
                }

                responses {
                    HttpStatusCode.OK { description = "Paginated list of orders" }
                    HttpStatusCode.BadRequest { description = "Invalid pagination parameters" }
                    HttpStatusCode.Forbidden { description = "User is not allowed to view orders of another user" }
                }
            }
    }

    object GetDetail {
        fun Route.get() =
            get<Orders.ById> { request ->
                val user = call.authenticatedUser()

                with(application.dependencies.resolve<GetOrderDetailRestController>()) {
                    GetOrderDetailRestController
                        .Context(
                            call = call,
                            orderId = Uuid.parse(request.id),
                            userId = user.id,
                            isAdmin = user.isAdmin,
                            includes = call.requestedIncludes(),
                        ).use()
                }
            }.describe {
                summary = "Detail of an order"
                tag("Orders")

                parameters {
                    header(INCLUDE_HEADER) {
                        description = "For example: trainSet,cargoType,station,wagon,user,railwayNode"
                    }
                }

                responses {
                    HttpStatusCode.OK { description = "Detail of an order with optional extended data" }
                    HttpStatusCode.Forbidden { description = "User is not allowed to view this order" }
                    HttpStatusCode.NotFound { description = "Order not found" }
                }
            }
    }

    object Create {
        fun Route.post() =
            post<Orders> {
                val user = call.requireCustomer() ?: return@post

                with(application.dependencies.resolve<CreateOrderRestController>()) {
                    CreateOrderRestController.Context(call, user.id).use()
                }
            }.describe {
                summary = "Create new order"
                tag("Orders")
                requestBody {
                    description = "New order data"
                    schema = jsonSchema<OrderRequestDTO>()
                }
                responses {
                    HttpStatusCode.Created { description = "Order was created and is in the queue" }
                    HttpStatusCode.BadRequest { description = "Bad data" }
                    HttpStatusCode.Forbidden { description = "Only users with the customer role can create orders" }
                }
            }
    }

    object Calculate {
        fun Route.post() =
            post<Orders.Calculate> {
                with(application.dependencies.resolve<CalculateOrderRestController>()) {
                    CalculateOrderRestController.Context(call, call.requestedIncludes()).use()
                }
            }.describe {
                summary = "Calculate estimated order price, wagons and route"
                tag("Orders")
                parameters {
                    header(INCLUDE_HEADER) {
                        description = "For example: railwayNode"
                    }
                }
                requestBody {
                    description = "Order parameters for price and route calculation"
                    schema = jsonSchema<OrderCalculateRequestDTO>()
                }
                responses {
                    HttpStatusCode.OK { description = "Order calculation result." }
                    HttpStatusCode.BadRequest { description = "Invalid request parameters or no route found." }
                }
            }
    }

    object Update {
        fun Route.put() =
            put<Orders.ById> { request ->
                val user = call.authenticatedUser()

                with(application.dependencies.resolve<UpdateOrderRestController>()) {
                    UpdateOrderRestController.Context(call, Uuid.parse(request.id), user.id, user.isAdmin).use()
                }
            }.describe {
                summary = "Update an existing order (only allowed in IN_QUEUE status)"
                tag("Orders")
                requestBody {
                    description = "Updated order data"
                    schema = jsonSchema<OrderRequestDTO>()
                }
                responses {
                    HttpStatusCode.OK { description = "Order was successfully updated." }
                    HttpStatusCode.BadRequest { description = "Invalid request data or no route found." }
                    HttpStatusCode.Forbidden { description = "User is not allowed to update this order." }
                    HttpStatusCode.NotFound { description = "Order not found." }
                    HttpStatusCode.Conflict { description = "Order is not in IN_QUEUE status." }
                }
            }
    }

    object Cancel {
        fun Route.post() =
            post<Orders.Cancel> { request ->
                val user = call.authenticatedUser()

                with(application.dependencies.resolve<CancelOrderRestController>()) {
                    CancelOrderRestController.Context(call, Uuid.parse(request.id), user.id, user.isAdmin).use()
                }
            }.describe {
                summary = "Cancel an order (only allowed in IN_QUEUE status); the order is kept with status CANCELLED"
                tag("Orders")
                responses {
                    HttpStatusCode.NoContent { description = "Order was cancelled." }
                    HttpStatusCode.Forbidden { description = "User is not allowed to cancel this order." }
                    HttpStatusCode.NotFound { description = "Order not found." }
                    HttpStatusCode.Conflict { description = "Order is not in IN_QUEUE status." }
                }
            }
    }
}
