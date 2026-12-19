package cz.feicargo.order.validation

import cz.feicargo.util.SampleStation
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.uuid.Uuid

class OrderValidatorTest {
    @Test
    fun `accept cargo within limits`() {
        listOf(1.0, 1.5, 99.5, 1500.0).forEach { weight -> validateCargo(weight = weight) }
        listOf(1.0, 1.5, 99.5, 3000.0).forEach { volume -> validateCargo(volume = volume) }
    }

    @Test
    fun `reject cargo out of limits`() {
        listOf(-10.0, 0.0, 0.5, 3000.5, Double.NaN, Double.POSITIVE_INFINITY).forEach { volume ->
            assertRejected("Cargo volume must be between 1.0 and 3000.0 m3.") { validateCargo(volume = volume) }
        }
        listOf(-10.0, 0.0, 0.5, 1500.5, Double.NaN, Double.POSITIVE_INFINITY).forEach { weight ->
            assertRejected("Cargo weight must be between 1.0 and 1500.0 t.") { validateCargo(weight = weight) }
        }
    }

    @Test
    fun `reject cargo which is not in half steps`() {
        listOf(1.1, 10.25, 99.99).forEach { value ->
            assertRejected("Cargo volume must be in increments of 0.5 m3.") { validateCargo(volume = value) }
            assertRejected("Cargo weight must be in increments of 0.5 t.") { validateCargo(weight = value) }
        }
    }

    @Test
    fun `reject same origin and destination`() {
        assertRejected("Origin and destination stations must be different.") {
            validateCargo(stationTo = SampleStation.PRAHA.id.value)
        }
    }

    @Test
    fun `accept name up to maximal length without surrounding spaces`() {
        validateDetails(name = "a")
        validateDetails(name = "  ${"a".repeat(100)}  ")
    }

    @Test
    fun `reject blank or too long name`() {
        listOf("", "   ", "\t\n").forEach { name ->
            assertRejected("Order name must not be blank.") { validateDetails(name = name) }
        }
        assertRejected("Order name must be at most 100 characters long.") { validateDetails(name = "a".repeat(101)) }
    }

    @Test
    fun `accept departure since midnight of seventh day`() {
        // 8. 12. 2026 00:00 v Praze
        val midnight = Instant.parse("2026-12-07T23:00:00Z")

        validateDetails(departure = midnight)
        assertRejected(DEPARTURE_TOO_EARLY) { validateDetails(departure = midnight.minusSeconds(1)) }
    }

    @Test
    fun `count days in Prague time zone`() {
        // V Praze už je 2. 12. 2026 00:30, v UTC ještě 1. 12.
        val now = Instant.parse("2026-12-01T23:30:00Z")
        val midnight = Instant.parse("2026-12-08T23:00:00Z")

        validateDetails(departure = midnight, now = now)
        assertRejected(DEPARTURE_TOO_EARLY) { validateDetails(departure = midnight.minusSeconds(1), now = now) }
    }

    @Test
    fun `respect change to summer time before departure`() {
        val now = Instant.parse("2027-03-25T12:00:00Z")
        // 1. 4. 2027 00:00 v Praze je už v letním čase
        val midnight = Instant.parse("2027-03-31T22:00:00Z")

        validateDetails(departure = midnight, now = now)
        assertRejected(DEPARTURE_TOO_EARLY) { validateDetails(departure = midnight.minusSeconds(1), now = now) }
    }

    @Test
    fun `accept arrival at least three days after departure`() {
        validateDetails(window = Duration.ofDays(3))
        assertRejected("Preferred arrival must be at least 3 days after preferred departure.") {
            validateDetails(window = Duration.ofDays(3).minusSeconds(1))
        }
    }

    @Test
    fun `reject arrival which is not after departure`() {
        listOf(Duration.ZERO, Duration.ofDays(-1)).forEach { window ->
            assertRejected("Preferred arrival must be after preferred departure.") { validateDetails(window = window) }
        }
    }

    @Test
    fun `allow to keep or postpone close original departure`() {
        val original = NOW.plus(Duration.ofDays(2))

        validateDetails(departure = original, originalDeparture = original)
        validateDetails(departure = original.plus(Duration.ofDays(1)), originalDeparture = original)
    }

    @Test
    fun `reject departure earlier than close original one`() {
        val original = NOW.plus(Duration.ofDays(2))

        assertRejected("Preferred departure cannot be moved earlier than the original departure.") {
            validateDetails(departure = original.minusSeconds(60), originalDeparture = original)
        }
    }

    @Test
    fun `compare original departure with precision of minutes`() {
        val original = NOW.plus(Duration.ofDays(2)).plusSeconds(45)

        validateDetails(departure = original.minusSeconds(45), originalDeparture = original)
        assertRejected("Preferred departure cannot be moved earlier than the original departure.") {
            validateDetails(departure = original.minusSeconds(46), originalDeparture = original)
        }
    }

    @Test
    fun `apply rule for new orders when original departure is far enough`() {
        val original = NOW.plus(Duration.ofDays(30))

        validateDetails(departure = NOW.plus(Duration.ofDays(10)), originalDeparture = original)
        assertRejected(DEPARTURE_TOO_EARLY) {
            validateDetails(departure = NOW.plus(Duration.ofDays(5)), originalDeparture = original)
        }
    }

    private fun validateCargo(
        stationTo: Uuid = SampleStation.OSTRAVA.id.value,
        volume: Double = 100.0,
        weight: Double = 100.0,
    ) = OrderValidator.validateCalculationInput(SampleStation.PRAHA.id.value, stationTo, volume, weight)

    private fun validateDetails(
        name: String = "Uhlí",
        departure: Instant = NOW.plus(Duration.ofDays(10)),
        window: Duration = Duration.ofDays(5),
        now: Instant = NOW,
        originalDeparture: Instant? = null,
    ) = OrderValidator.validateOrderDetails(name, departure, departure.plus(window), now, originalDeparture)

    private fun assertRejected(
        message: String,
        validate: () -> Unit,
    ) = assertEquals(message, assertFailsWith<IllegalArgumentException> { validate() }.message)

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-01T12:00:00Z")

        const val DEPARTURE_TOO_EARLY = "Preferred departure must be at least 7 days in the future."
    }
}
