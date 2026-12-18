package cz.feicargo.locomotive.peristence.exposed

import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import cz.feicargo.locomotive.persistence.exposed.LocomotiveExposedRepository
import cz.feicargo.util.ExposedRepositoryTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LocomotiveExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: LocomotiveRepository = LocomotiveExposedRepository()

    @Test
    fun `select all locomotives`() =
        repositoryTest {
            repository.select().also { result ->
                assertEquals(5, result.size)
                assertEquals((1L..5L).toSet(), result.map { it.id.value }.toSet())
            }
        }

    @Test
    fun `select one locomotive by ID`() =
        repositoryTest {
            repository.select(EFFI_SHUNTER.id).also { result ->
                assertEquals(listOf(EFFI_SHUNTER), result)
            }
        }

    @Test
    fun `select no locomotive with invalid ID`() =
        repositoryTest {
            repository.select(Locomotive.Id(999)).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `select more locomotives by ID`() =
        repositoryTest {
            val ids =
                listOf(
                    EFFI_SHUNTER.id,
                    VECTRON.id,
                    Locomotive.Id(999),
                )

            repository.select(ids).also { result ->
                assertEquals(setOf(EFFI_SHUNTER, VECTRON), result.toSet())
            }
        }

    @Test
    fun `select no locomotives by empty ID list`() =
        repositoryTest {
            repository.select(emptyList<Locomotive.Id>()).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `reject select by unsupported value`() =
        repositoryTest {
            assertFailsWith<NotImplementedError> { repository.select(1.5) }
        }

    // Hodnoty z migrace V01_00_60__insert_locomotives.sql
    private companion object {
        val EFFI_SHUNTER =
            Locomotive(
                id = Locomotive.Id(1),
                name = Locomotive.Name("CZ LOKO EffiShunter 1000"),
                maxTowingWeight = Locomotive.Weight(1200.0),
                maxSpeed = Locomotive.Speed(100.0),
                fixedRentPrice = Locomotive.Price(18000.0),
            )

        val VECTRON =
            Locomotive(
                id = Locomotive.Id(5),
                name = Locomotive.Name("Siemens Vectron MS"),
                maxTowingWeight = Locomotive.Weight(3200.0),
                maxSpeed = Locomotive.Speed(160.0),
                fixedRentPrice = Locomotive.Price(48000.0),
            )
    }
}
