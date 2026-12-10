package cz.feicargo.application

import cz.feicargo.order.service.OrderStatusSyncService
import cz.feicargo.trainset.service.TrainAssemblyService
import cz.feicargo.user.service.KeycloakUserSyncService
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.plugins.di.dependencies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

fun Application.schedulingModule() {
    launchPeriodic(
        name = "train assembly",
        initialDelay = 1.minutes,
        interval = 24.hours,
    ) {
        val result = dependencies.resolve<TrainAssemblyService>().assembleTrains()
        if (result.createdTrainSetsCount > 0) {
            log.info(
                "Scheduled train assembly created {} train set(s) for {} order(s): {}",
                result.createdTrainSetsCount,
                result.assignedOrdersCount,
                result.createdTrainSetCodes,
            )
        }
        if (result.unfulfillableOrdersCount > 0) {
            log.warn(
                "Train assembly: {} queued order(s) cannot be fulfilled and were marked as EXPIRED",
                result.unfulfillableOrdersCount,
            )
        }
    }

    launchPeriodic(
        name = "order status sync",
        initialDelay = 1.minutes,
        interval = 30.minutes,
    ) {
        val syncResult = dependencies.resolve<OrderStatusSyncService>().syncOrderStatuses()
        if (syncResult.movedToInTransitCount > 0 || syncResult.movedToDeliveredCount > 0) {
            log.info(
                "Scheduled order status sync: {} order(s) -> IN_TRANSIT, {} order(s) -> DELIVERED",
                syncResult.movedToInTransitCount,
                syncResult.movedToDeliveredCount,
            )
        }
    }

    // Keycloak běží bez perzistence a po restartu má všechny účty povolené – blokace
    // z databáze do něj proto propisujeme hned po startu a pak pravidelně
    launchPeriodic(
        name = "Keycloak user sync",
        initialDelay = 10.seconds,
        interval = 10.minutes,
        retryDelay = 30.seconds,
    ) {
        val result = dependencies.resolve<KeycloakUserSyncService>().syncBlockedStates()
        if (result.updatedCount > 0) {
            log.info("Keycloak user sync updated {} account(s)", result.updatedCount)
        }
        if (result.missingInKeycloakCount > 0) {
            log.warn(
                "Keycloak user sync: {} user(s) from database do not exist in Keycloak",
                result.missingInKeycloakCount,
            )
        }
    }
}

/**
 * Spouští [job] opakovaně s odstupem [interval]. Po chybě se další pokus provede
 * za [retryDelay] (výchozí je stejný jako [interval]).
 */
private fun Application.launchPeriodic(
    name: String,
    initialDelay: Duration,
    interval: Duration,
    retryDelay: Duration = interval,
    job: suspend () -> Unit,
) {
    launch {
        delay(initialDelay)
        while (isActive) {
            val nextDelay =
                try {
                    job()
                    interval
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.error("Scheduled $name failed", e)
                    retryDelay
                }
            delay(nextDelay)
        }
    }
}
