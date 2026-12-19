package cz.feicargo.order.service.implementation

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.order.service.OrderCalculationResult
import cz.feicargo.util.FakeRouteService
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryCargoTypeRepository
import cz.feicargo.util.InMemoryLocomotiveRepository
import cz.feicargo.util.InMemoryWagonRepository
import cz.feicargo.util.SAMPLE_NODE
import cz.feicargo.util.SampleCargoType
import cz.feicargo.util.SampleLocomotive
import cz.feicargo.util.SampleStation
import cz.feicargo.util.SampleWagon
import cz.feicargo.wagon.entity.Wagon
import kotlinx.coroutines.runBlocking
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.uuid.Uuid

class OrderCalculationServiceImplTest {
    /** Příklad z `project.md` (8.3). */
    @Test
    fun `calculate price of coal transport`() =
        runBlocking<Unit> {
            val result = calculate(volume = 250.0, weight = 300.0, routeLengthKm = 350.0)

            assertEquals(
                OrderCalculationResult(
                    cargoType = SampleCargoType.COAL,
                    wagon = SampleWagon.EAOS,
                    wagonCount = 6,
                    routeNodes = ROUTE,
                    routeLengthKm = 350.0,
                    wagonFixedPrice = BigDecimal("12000.00"),
                    wagonDistancePrice = BigDecimal("19950.00"),
                    wagonsTotalPrice = BigDecimal("31950.00"),
                    energyPrice = BigDecimal("18144.00"),
                    maxLocomotivePrice = BigDecimal("48000.00"),
                    totalPrice = BigDecimal("98094.00"),
                    remainingWeightCapacity = 48.0,
                    remainingVolumeCapacity = 182.0,
                ),
                result,
            )
        }

    @Test
    fun `choose wagon by cargo type`() =
        runBlocking<Unit> {
            mapOf(
                SampleCargoType.WOOD to SampleWagon.ROOS,
                SampleCargoType.COAL to SampleWagon.EAOS,
                SampleCargoType.IRON_ORE to SampleWagon.FALNS,
                SampleCargoType.BULK_MATERIALS to SampleWagon.TADNS,
                SampleCargoType.LIQUID_CHEMICALS to SampleWagon.ZACNS,
            ).forEach { (cargoType, wagon) ->
                assertEquals(wagon, calculate(cargoTypeId = cargoType.id).wagon, cargoType.name.value)
            }
        }

    @Test
    fun `determine wagon count by stricter of weight and volume`() =
        runBlocking<Unit> {
            // Eaos uveze 58 t a 72 m3
            assertEquals(1, calculate(volume = 1.0, weight = 1.0).wagonCount)
            assertEquals(1, calculate(volume = 72.0, weight = 58.0).wagonCount)
            assertEquals(2, calculate(volume = 72.0, weight = 58.5).wagonCount)
            assertEquals(2, calculate(volume = 72.5, weight = 58.0).wagonCount)
            assertEquals(42, calculate(volume = 3000.0, weight = 1500.0).wagonCount)
        }

    @Test
    fun `round prices to hundredths`() =
        runBlocking<Unit> {
            // Pronájem 12,35 * 9,5 = 117,325 Kč, energie 12,35 * 32 * 0,12 = 47,424 Kč
            val result = calculate(volume = 10.0, weight = 10.0, routeLengthKm = 12.35)

            assertEquals(BigDecimal("117.33"), result.wagonDistancePrice)
            assertEquals(BigDecimal("47.42"), result.energyPrice)
            assertEquals(BigDecimal("50164.75"), result.totalPrice)
        }

    @Test
    fun `reject invalid cargo`() =
        runBlocking<Unit> {
            val error = assertFailsWith<IllegalArgumentException> { calculate(weight = 0.0) }

            assertEquals("Cargo weight must be between 1.0 and 1500.0 t.", error.message)
        }

    @Test
    fun `reject stations without connection`() =
        runBlocking<Unit> {
            val error = assertFailsWith<IllegalArgumentException> { calculate(route = emptyList()) }

            assertEquals("No railway route found between the selected stations.", error.message)
        }

    @Test
    fun `reject unknown cargo type`() =
        runBlocking<Unit> {
            assertFailsWith<IllegalArgumentException> { calculate(cargoTypeId = CargoType.Id(99)) }
        }

    /** Chyba konfigurace není chyba klienta, nesmí tedy skončit odpovědí 400. */
    @Test
    fun `fail when catalogues are incomplete`() =
        runBlocking<Unit> {
            val unmapped = CargoType(CargoType.Id(6), CargoType.Name("LIVESTOCK"))

            assertFailsWith<IllegalStateException> { calculate(cargoTypeId = unmapped.id, cargoTypes = listOf(unmapped)) }
            assertFailsWith<IllegalStateException> { calculate(wagons = listOf(SampleWagon.ROOS)) }
            assertFailsWith<IllegalStateException> { calculate(locomotives = emptyList()) }
        }

    private suspend fun calculate(
        cargoTypeId: CargoType.Id = SampleCargoType.COAL.id,
        volume: Double = 100.0,
        weight: Double = 100.0,
        route: List<Uuid> = ROUTE,
        routeLengthKm: Double = 350.0,
        cargoTypes: List<CargoType> = SampleCargoType.ALL,
        wagons: List<Wagon> = SampleWagon.ALL,
        locomotives: List<Locomotive> = SampleLocomotive.ALL,
    ): OrderCalculationResult {
        val transactions = FakeTransactionManager()
        val service =
            OrderCalculationServiceImpl(
                routeService = FakeRouteService(route, routeLengthKm),
                cargoTypeRepository = InMemoryCargoTypeRepository(transactions, cargoTypes),
                wagonRepository = InMemoryWagonRepository(transactions, wagons),
                locomotiveRepository = InMemoryLocomotiveRepository(transactions, locomotives),
                transactionManager = transactions,
            )
        return service.calculate(
            stationFrom = SampleStation.PRAHA.id.value,
            stationTo = SampleStation.OSTRAVA.id.value,
            cargoTypeId = cargoTypeId,
            volume = volume,
            weight = weight,
        )
    }

    private companion object {
        val ROUTE = listOf(SampleStation.PRAHA.id.value, SAMPLE_NODE, SampleStation.OSTRAVA.id.value)
    }
}
