package cz.feicargo.util

import cz.feicargo.order.api.rest.dto.request.OrderCargoRequestDTO
import cz.feicargo.order.api.rest.dto.request.OrderRequestDTO
import cz.feicargo.order.api.rest.dto.request.OrderRouteRequestDTO
import java.time.Instant
import java.time.temporal.ChronoUnit

const val UNKNOWN_ID = "00000000-0000-0000-0000-000000000000"

object TestStation {
    const val PRAHA = "71c9cdbf-ed69-5dbe-bc45-4f678ca1242c"
    const val PARDUBICE = "69fc8ac3-3141-5781-943c-7f9415eae880"
    const val PRELOUC = "5c2bd457-927e-5454-acb4-27a300aa0d18"
    const val BRNO = "d4783576-b7ae-5d6b-8cb5-19c5dc8f837e"
    const val OSTRAVA = "82cf53b9-05f5-5e78-b6d2-657c1931558f"
    const val PLZEN = "b10d209e-664a-5099-83dd-51fc78566e34"
}

/** Objednávky z migrace `insert_complex_test_data`. */
object TestOrder {
    const val HARRY_DELIVERED = "cccccccc-cccc-cccc-cccc-ccccccccccc1"
    const val HARRY_IN_TRANSIT = "cccccccc-cccc-cccc-cccc-ccccccccccc2"
    const val RON_IN_TRANSIT = "cccccccc-cccc-cccc-cccc-ccccccccccc3"
    const val RON_CONFIRMED = "cccccccc-cccc-cccc-cccc-ccccccccccc4"

    /** Preferovaný odjezd 2026-12-19T07:00:00Z. */
    const val HARRY_IN_QUEUE = "cccccccc-cccc-cccc-cccc-ccccccccccc5"
    const val HARRY_IN_QUEUE_SHORT = "cccccccc-cccc-cccc-cccc-ccccccccccc6"
    const val RON_IN_QUEUE = "cccccccc-cccc-cccc-cccc-ccccccccccc7"

    val OF_HARRY = setOf(HARRY_DELIVERED, HARRY_IN_TRANSIT, HARRY_IN_QUEUE, HARRY_IN_QUEUE_SHORT)
    val OF_RON = setOf(RON_IN_TRANSIT, RON_CONFIRMED, RON_IN_QUEUE)
}

/** Vlakové soupravy z migrace `insert_complex_test_data`. */
object TestTrainSet {
    const val DELIVERED = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb1"

    /** Veze objednávky [TestOrder.HARRY_IN_TRANSIT] a [TestOrder.RON_IN_TRANSIT]. */
    const val SHARED = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb2"
    const val CONFIRMED = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb3"
}

fun daysFromNow(days: Long): Instant = Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES)

/** Platný požadavek na vytvoření nebo úpravu objednávky. */
fun orderRequest(
    name: String = "Uhlí pro elektrárnu",
    preferredDeparture: String = daysFromNow(30).toString(),
    preferredArrival: String = daysFromNow(40).toString(),
    stationFrom: String = TestStation.PARDUBICE,
    stationTo: String = TestStation.PRELOUC,
    cargoTypeId: Long = 2,
    volume: Double = 100.0,
    weight: Double = 100.5,
) = OrderRequestDTO(
    name = name,
    preferredDeparture = preferredDeparture,
    preferredArrival = preferredArrival,
    route = OrderRouteRequestDTO(stationFrom, stationTo),
    cargo = OrderCargoRequestDTO(cargoTypeId, volume, weight),
)
