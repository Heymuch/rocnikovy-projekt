package cz.feicargo.application

import cz.feicargo.order.service.OrderStatusSyncService
import cz.feicargo.trainset.service.TrainAssemblyService
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.plugins.di.dependencies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

fun Application.schedulingModule() {
    launch {
        delay(1.minutes)
        while (isActive) {
            try {
                val assemblyService = dependencies.resolve<TrainAssemblyService>()
                val result = assemblyService.assembleTrains()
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
                        "Train assembly: {} queued order(s) can no longer meet their preferred arrival",
                        result.unfulfillableOrdersCount,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Scheduled train assembly failed", e)
            }

            delay(24.hours)
        }
    }

    launch {
        delay(1.minutes)
        while (isActive) {
            try {
                val statusSyncService = dependencies.resolve<OrderStatusSyncService>()
                val syncResult = statusSyncService.syncOrderStatuses()
                if (syncResult.movedToInTransitCount > 0 || syncResult.movedToDeliveredCount > 0) {
                    log.info(
                        "Scheduled order status sync: {} order(s) -> IN_TRANSIT, {} order(s) -> DELIVERED",
                        syncResult.movedToInTransitCount,
                        syncResult.movedToDeliveredCount,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Scheduled order status sync failed", e)
            }

            delay(30.minutes)
        }
    }
}
