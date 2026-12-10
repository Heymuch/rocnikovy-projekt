package cz.feicargo.trainset.api.rest.route

import cz.feicargo.application.requireAdmin
import cz.feicargo.commons.controller.rest.INCLUDE_HEADER
import cz.feicargo.commons.controller.rest.requestedIncludes
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.trainset.api.rest.TrainSets
import cz.feicargo.trainset.api.rest.controller.AssembleTrainSetsRestController
import cz.feicargo.trainset.api.rest.controller.GetTrainSetDetailRestController
import cz.feicargo.trainset.api.rest.controller.SearchTrainSetsRestController
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.di.dependencies
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.routing.Route
import io.ktor.server.routing.application
import io.ktor.server.routing.openapi.describe
import io.ktor.utils.io.ExperimentalKtorApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalKtorApi::class)
object TrainSetRoutes {
    object Search {
        fun Route.get() =
            get<TrainSets.Search> { request ->
                call.requireAdmin() ?: return@get

                with(application.dependencies.resolve<SearchTrainSetsRestController>()) {
                    SearchTrainSetsRestController
                        .Context(
                            call = call,
                            pageRequest = PageRequest(request.page, request.size),
                            includes = call.requestedIncludes(),
                        ).use()
                }
            }.describe {
                summary = "Overview train sets with pagination"
                tag("TrainSets")
                parameters {
                    header(INCLUDE_HEADER) {
                        description = "For example: station"
                    }
                }
                responses {
                    HttpStatusCode.OK { description = "Paginated list of train sets" }
                    HttpStatusCode.BadRequest { description = "Invalid pagination parameters" }
                    HttpStatusCode.Forbidden { description = "Admin access required" }
                }
            }
    }

    object GetDetail {
        fun Route.get() =
            get<TrainSets.Detail> { request ->
                call.requireAdmin() ?: return@get

                with(application.dependencies.resolve<GetTrainSetDetailRestController>()) {
                    GetTrainSetDetailRestController.Context(call, Uuid.parse(request.id), call.requestedIncludes()).use()
                }
            }.describe {
                summary = "Detail of a train set with orders (for Admin)"
                tag("TrainSets")

                parameters {
                    header(INCLUDE_HEADER) {
                        description = "For example: locomotive,wagon,station,cargoType,railwayNode"
                    }
                }

                responses {
                    HttpStatusCode.OK { description = "Detail of train set with orders" }
                    HttpStatusCode.NotFound { description = "Train set not found" }
                }
            }
    }

    object Assemble {
        fun Route.post() =
            post<TrainSets.Assemble> {
                call.requireAdmin() ?: return@post

                with(application.dependencies.resolve<AssembleTrainSetsRestController>()) {
                    AssembleTrainSetsRestController.Context(call).use()
                }
            }.describe {
                summary = "Manually trigger train assembly for queued orders (for Admin)"
                tag("TrainSets")
                responses {
                    HttpStatusCode.OK { description = "Summary of assembled train sets" }
                    HttpStatusCode.Forbidden { description = "Admin access required" }
                }
            }
    }
}
