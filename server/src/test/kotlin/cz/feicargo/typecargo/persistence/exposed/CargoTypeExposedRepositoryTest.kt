package cz.feicargo.typecargo.persistence.exposed

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.cargotype.persistence.CargoTypeRepository
import cz.feicargo.cargotype.persistence.exposed.CargoTypeExposedRepository
import cz.feicargo.util.ExposedRepositoryTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CargoTypeExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: CargoTypeRepository = CargoTypeExposedRepository()

    @Test
    fun `select all cargo types`() =
        repositoryTest {
            repository.selectAll().also { result ->
                assertTrue(result.isNotEmpty())
                assertEquals(5, result.size)
            }
        }

    @Test
    fun `select one cargo type by ID`() =
        repositoryTest {
            repository.selectById(CargoType.Id(1)).also { result ->
                assertNotNull(result)
                assertEquals(1, result.id.value)
                assertEquals("WOOD", result.name.value)
            }
        }

    @Test
    fun `select no cargo type by invalid ID`() =
        repositoryTest {
            repository.selectById(CargoType.Id(999)).also { result ->
                assertNull(result)
            }
        }

    @Test
    fun `select more cargo types by ID`() =
        repositoryTest {
            val ids =
                listOf(
                    CargoType.Id(1),
                    CargoType.Id(2),
                )

            repository.selectById(ids).also { result ->
                assertTrue(result.isNotEmpty())
                assertEquals(2, result.size)
            }
        }

    @Test
    fun `select no cargo types by ID`() =
        repositoryTest {
            val ids =
                listOf(
                    CargoType.Id(999),
                )

            repository.selectById(ids).also { result ->
                assertTrue(result.isEmpty())
            }
        }
}
