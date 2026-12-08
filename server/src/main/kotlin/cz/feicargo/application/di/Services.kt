package cz.feicargo.application.di

import cz.feicargo.notification.sender.AsyncEmailDispatcher
import cz.feicargo.notification.sender.EmailSender
import cz.feicargo.notification.sender.SmtpEmailSender
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.notification.service.implementation.EmailNotificationServiceImpl
import cz.feicargo.order.service.OrderCalculationService
import cz.feicargo.order.service.OrderStatusSyncService
import cz.feicargo.order.service.implementation.OrderCalculationServiceImpl
import cz.feicargo.order.service.implementation.OrderStatusSyncServiceImpl
import cz.feicargo.route.service.RouteService
import cz.feicargo.route.service.implementation.RoutePostgresService
import cz.feicargo.trainset.service.TrainAssemblyService
import cz.feicargo.trainset.service.implementation.TrainAssemblyServiceImpl
import cz.feicargo.user.service.KeycloakUserService
import cz.feicargo.user.service.KeycloakUserSyncService
import cz.feicargo.user.service.implementation.KeycloakUserServiceImpl
import cz.feicargo.user.service.implementation.KeycloakUserSyncServiceImpl
import io.ktor.server.plugins.di.DependencyRegistry

fun DependencyRegistry.services() {
    provide<RouteService> {
        RoutePostgresService(
            railwayGraphRepository = resolve(),
            transactionManager = resolve(),
        )
    }

    provide<OrderCalculationService> {
        OrderCalculationServiceImpl(
            routeService = resolve(),
            cargoTypeRepository = resolve(),
            wagonRepository = resolve(),
            locomotiveRepository = resolve(),
            transactionManager = resolve(),
        )
    }

    provide<TrainAssemblyService> {
        TrainAssemblyServiceImpl(
            orderRepository = resolve(),
            trainSetRepository = resolve(),
            wagonRepository = resolve(),
            locomotiveRepository = resolve(),
            routeService = resolve(),
            userRepository = resolve(),
            stationRepository = resolve(),
            emailNotificationService = resolve(),
            transactionManager = resolve(),
        )
    }

    provide<OrderStatusSyncService> {
        OrderStatusSyncServiceImpl(
            orderRepository = resolve(),
            trainSetRepository = resolve(),
            userRepository = resolve(),
            stationRepository = resolve(),
            emailNotificationService = resolve(),
            transactionManager = resolve(),
        )
    }

    provide<KeycloakUserService> {
        KeycloakUserServiceImpl(
            config = resolve(),
        )
    }

    provide<KeycloakUserSyncService> {
        KeycloakUserSyncServiceImpl(
            userRepository = resolve(),
            keycloakUserService = resolve(),
            transactionManager = resolve(),
        )
    }

    provide<EmailSender> {
        SmtpEmailSender(
            config = resolve(),
        )
    }

    provide<AsyncEmailDispatcher> {
        AsyncEmailDispatcher(
            sender = resolve(),
        )
    }

    provide<EmailNotificationService> {
        EmailNotificationServiceImpl(
            dispatcher = resolve(),
        )
    }
}
