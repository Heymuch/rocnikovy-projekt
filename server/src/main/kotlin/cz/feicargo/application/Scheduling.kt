package cz.feicargo.application

import cz.feicargo.trainset.service.TrainAssemblyService
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.plugins.di.dependencies
import io.ktor.utils.io.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

fun Application.schedulingModule() {
    launch {
        // Krátké zpoždění po startu serveru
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

            // TODO: Zde později doplníme i automatické přepínání stavů (CONFIRMED -> IN_TRANSIT -> DELIVERED)

            delay(1.hours)
        }
    }
}
