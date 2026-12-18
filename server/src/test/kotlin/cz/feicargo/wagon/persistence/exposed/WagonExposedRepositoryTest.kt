package cz.feicargo.wagon.persistence.exposed

import cz.feicargo.util.ExposedRepositoryTest
import cz.feicargo.wagon.entity.Wagon
import cz.feicargo.wagon.persistence.WagonRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WagonExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: WagonRepository = WagonExposedRepository()

    @Test
    fun `select wagons by ID`() =
        repositoryTest {
            repository.selectByIds(listOf(ROOS.id.value, ZACNS.id.value, 999)).also { result ->
                assertEquals(setOf(ROOS, ZACNS), result.toSet())
            }
        }

    @Test
    fun `select no wagons by invalid ID`() =
        repositoryTest {
            repository.selectByIds(listOf(999)).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `select no wagons by empty ID list`() =
        repositoryTest {
            repository.selectByIds(emptyList()).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `find wagon by name`() =
        repositoryTest {
            assertEquals(ZACNS, repository.findByName("Zacns"))
        }

    @Test
    fun `find no wagon by unknown name`() =
        repositoryTest {
            assertNull(repository.findByName("Neexistující"))
        }

    // Hodnoty z migrace V01_00_50__insert_wagons.sql
    private companion object {
        val ROOS =
            Wagon(
                id = Wagon.Id(1),
                name = "Roos",
                tareWeight = 24.5,
                netCapacityWeight = 65.5,
                grossWeightLimit = 90.0,
                volumeCapacity = 115.0,
                rentPrice = 10.0,
                fixedRentPrice = 1800.0,
            )

        val ZACNS =
            Wagon(
                id = Wagon.Id(5),
                name = "Zacns",
                tareWeight = 23.5,
                netCapacityWeight = 66.5,
                grossWeightLimit = 90.0,
                volumeCapacity = 95.0,
                rentPrice = 16.5,
                fixedRentPrice = 3200.0,
            )
    }
}
