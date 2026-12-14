package cz.feicargo.station.api.rest.route

import cz.feicargo.commons.page.PageRequest
import cz.feicargo.station.api.rest.Stations
import cz.feicargo.station.api.rest.controller.SearchForStationsRestController
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.di.dependencies
import io.ktor.server.resources.get
import io.ktor.server.routing.Route
import io.ktor.server.routing.application
import io.ktor.server.routing.openapi.describe
import io.ktor.utils.io.ExperimentalKtorApi

@OptIn(ExperimentalKtorApi::class)
object StationsRoutes {
    object Search {
        fun Route.route() =
            get<Stations.Search> { request ->
                with(application.dependencies.resolve<SearchForStationsRestController>()) {
                    SearchForStationsRestController
                        .Context(
                            call = call,
                            query = request.query,
                            pageRequest = PageRequest(request.page, request.size),
                        ).use()
                }
            }.describe {
                summary = "Search for stations with optional fulltext query and pagination"
                tag("Stations")
                responses {
                    HttpStatusCode.OK { description = "Paginated list of matching stations." }
                    HttpStatusCode.BadRequest { description = "Invalid pagination parameters." }
                }
            }
    }

    object Get {
        fun Route.route() = get<Stations.Get> {}
    }
}
