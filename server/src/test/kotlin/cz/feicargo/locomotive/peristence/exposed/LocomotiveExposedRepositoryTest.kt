package cz.feicargo.locomotive.peristence.exposed

import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import cz.feicargo.locomotive.persistence.exposed.LocomotiveExposedRepository
import cz.feicargo.util.ExposedRepositoryTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocomotiveExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: LocomotiveRepository = LocomotiveExposedRepository()

    @Test
    fun `select all locomotives`() =
        repositoryTest {
            repository.selectAll().also { result ->
                assertTrue(result.isNotEmpty())
                assertEquals(5, result.size)
            }
        }

    @Test
    fun `select one locomotive by ID`() =
        repositoryTest {
            repository.selectbyId(Locomotive.Id(1)).also { result ->
                assertNotNull(result)
                assertEquals(1, result.id.value)
                assertEquals("CZ LOKO EffiShunter 1000", result.name.value)
                assertEquals(1200.0, result.maxTowingWeight.value)
                assertEquals(100.0, result.maxSpeed.value)
                assertEquals(18000.0, result.fixedRentPrice.value)
            }
        }

    @Test
    fun `select no locomotive with invalid ID`() =
        repositoryTest {
            repository.selectbyId(Locomotive.Id(999)).also { result ->
                assertNull(result)
            }
        }
}
