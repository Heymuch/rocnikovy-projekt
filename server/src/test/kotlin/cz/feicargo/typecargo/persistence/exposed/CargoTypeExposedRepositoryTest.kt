package cz.feicargo.typecargo.persistence.exposed

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.cargotype.persistence.CargoTypeRepository
import cz.feicargo.cargotype.persistence.exposed.CargoTypeExposedRepository
import cz.feicargo.util.ExposedRepositoryTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CargoTypeExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: CargoTypeRepository = CargoTypeExposedRepository()

    @Test
    fun `select all cargo types`() =
        repositoryTest {
            repository.select().also { result ->
                assertEquals(
                    setOf(WOOD, COAL, IRON_ORE, BULK_MATERIALS, LIQUID_CHEMICALS),
                    result.toSet(),
                )
                assertEquals(5, result.size)
            }
        }

    @Test
    fun `select one cargo type by ID`() =
        repositoryTest {
            repository.select(WOOD.id).also { result ->
                assertEquals(listOf(WOOD), result)
            }
        }

    @Test
    fun `select no cargo type by invalid ID`() =
        repositoryTest {
            repository.select(CargoType.Id(999)).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `select more cargo types by ID`() =
        repositoryTest {
            val ids =
                listOf(
                    WOOD.id,
                    COAL.id,
                    CargoType.Id(999),
                )

            repository.select(ids).also { result ->
                assertEquals(setOf(WOOD, COAL), result.toSet())
            }
        }

    @Test
    fun `select no cargo types by ID`() =
        repositoryTest {
            val ids =
                listOf(
                    CargoType.Id(999),
                )

            repository.select(ids).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `select no cargo types by empty ID list`() =
        repositoryTest {
            repository.select(emptyList<CargoType.Id>()).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `reject select by unsupported value`() =
        repositoryTest {
            assertFailsWith<NotImplementedError> { repository.select(1.5) }
        }

    // Hodnoty z migrace V01_00_40__insert_cargo_types.sql
    private companion object {
        val WOOD = CargoType(CargoType.Id(1), CargoType.Name("WOOD"))
        val COAL = CargoType(CargoType.Id(2), CargoType.Name("COAL"))
        val IRON_ORE = CargoType(CargoType.Id(3), CargoType.Name("IRON_ORE"))
        val BULK_MATERIALS = CargoType(CargoType.Id(4), CargoType.Name("BULK_MATERIALS"))
        val LIQUID_CHEMICALS = CargoType(CargoType.Id(5), CargoType.Name("LIQUID_CHEMICALS"))
    }
}
