package cz.feicargo.application

import cz.feicargo.cargotype.api.rest.route.CargoTypeRoutes
import cz.feicargo.order.api.rest.route.OrderRoutes
import cz.feicargo.station.api.rest.route.StationsRoutes
import cz.feicargo.trainset.api.rest.route.TrainSetRoutes
import cz.feicargo.user.api.rest.route.UserRoutes
import io.ktor.http.ContentType
import io.ktor.openapi.OpenApiInfo
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.swagger.swaggerUI
import io.ktor.server.resources.Resources
import io.ktor.server.routing.openapi.OpenApiDocSource
import io.ktor.server.routing.route
import io.ktor.server.routing.routing

fun Application.routingModule() {
    install(Resources)

    routing {
        authenticate("swagger") {
            swaggerUI("/docs/swagger") {
                info = OpenApiInfo(title = "FEICargo", version = "1.0.0")
                source =
                    OpenApiDocSource.Routing(
                        contentType = ContentType.Application.Yaml,
                    )
            }
        }
        
        authenticate(AUTH_JWT) {
            install(UserAccessPlugin)
            route("/api") {
                with(StationsRoutes.Search) { route() }
                with(StationsRoutes.Get) { route() }
                with(CargoTypeRoutes.GetAll) { get() }
                with(TrainSetRoutes.Search) { get() }
                with(TrainSetRoutes.GetDetail) { get() }
                with(OrderRoutes.Search) { get() }
                with(OrderRoutes.GetDetail) { get() }
                with(OrderRoutes.Create) { post() }
                with(OrderRoutes.Calculate) { post() }
                with(OrderRoutes.Update) { put() }
                with(OrderRoutes.Cancel) { post() }
                with(UserRoutes.Search) { get() }
                with(UserRoutes.Block) { patch() }
                with(TrainSetRoutes.Assemble) { post() }
            }
        }
    }
}
