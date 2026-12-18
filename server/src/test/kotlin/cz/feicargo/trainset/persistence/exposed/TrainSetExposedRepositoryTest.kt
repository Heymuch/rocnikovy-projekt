package cz.feicargo.trainset.persistence.exposed

import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.trainset.persistence.TrainSetRepository
import cz.feicargo.util.ExposedRepositoryTest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class TrainSetExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: TrainSetRepository = TrainSetExposedRepository()

    @Test
    fun `find train set by ID`() =
        repositoryTest {
            assertEquals(TRAIN_1, repository.findById(TRAIN_1.id.value))
        }

    @Test
    fun `find no train set by invalid ID`() =
        repositoryTest {
            assertNull(repository.findById(Uuid.NIL))
        }

    @Test
    fun `select train sets by ID`() =
        repositoryTest {
            repository.selectByIds(listOf(TRAIN_1.id.value, TRAIN_3.id.value, Uuid.NIL)).also { result ->
                assertEquals(setOf(TRAIN_1, TRAIN_3), result.toSet())
            }
        }

    @Test
    fun `select no train sets by empty ID list`() =
        repositoryTest {
            repository.selectByIds(emptyList()).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `create train set`() =
        repositoryTest {
            val trainSet = newTrainSet("2100-01-01T08:00:00Z")

            assertEquals(trainSet, repository.create(trainSet))
            assertEquals(trainSet, repository.findById(trainSet.id.value))
        }

    @Test
    fun `search upcoming train sets from nearest and then past ones from latest`() =
        repositoryTest {
            val pastOlder = repository.create(newTrainSet("2000-01-01T08:00:00Z"))
            val upcomingLater = repository.create(newTrainSet("2101-01-01T08:00:00Z"))
            val pastNewer = repository.create(newTrainSet("2001-01-01T08:00:00Z"))
            val upcomingSooner = repository.create(newTrainSet("2100-01-01T08:00:00Z"))
            val created = setOf(pastOlder, upcomingLater, pastNewer, upcomingSooner)

            repository.search(page = 0, size = 100).also { (items, totalCount) ->
                assertEquals(SEED_COUNT + 4L, totalCount)
                // Pořadí souprav z migrace vůči nim závisí na aktuálním datu
                assertEquals(
                    listOf(upcomingSooner, upcomingLater, pastNewer, pastOlder),
                    items.filter { it in created },
                )
            }
        }

    @Test
    fun `search train sets by pages`() =
        repositoryTest {
            val all = repository.search(page = 0, size = 100).first
            val first = repository.search(page = 0, size = 2)
            val second = repository.search(page = 1, size = 2)

            assertEquals(SEED_COUNT, all.size)
            assertEquals(all.take(2) to SEED_COUNT.toLong(), first)
            assertEquals(all.drop(2) to SEED_COUNT.toLong(), second)
        }

    private fun newTrainSet(departure: String): TrainSet {
        val departureDate = Instant.parse(departure)
        val id = Uuid.random()

        return TrainSet(
            id = TrainSet.Id(id),
            code = "TEST-$id",
            locomotiveId = 2,
            stationFrom = PRAHA,
            stationTo = BRNO,
            departureDate = departureDate,
            arrivalDate = departureDate.plusSeconds(3600),
            expirationDate = departureDate.plusSeconds(7200),
        )
    }

    // Soupravy z migrace V01_00_80__insert_complex_test_data.sql
    private companion object {
        const val SEED_COUNT = 3

        val PRAHA = Uuid.parse("71c9cdbf-ed69-5dbe-bc45-4f678ca1242c")
        val BRNO = Uuid.parse("d4783576-b7ae-5d6b-8cb5-19c5dc8f837e")
        val OSTRAVA = Uuid.parse("82cf53b9-05f5-5e78-b6d2-657c1931558f")
        val PLZEN = Uuid.parse("b10d209e-664a-5099-83dd-51fc78566e34")

        val TRAIN_1 =
            TrainSet(
                id = TrainSet.Id(Uuid.parse("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb1")),
                code = "TRAIN-2026-001",
                locomotiveId = 4,
                stationFrom = PRAHA,
                stationTo = OSTRAVA,
                departureDate = Instant.parse("2026-11-24T07:00:00Z"),
                arrivalDate = Instant.parse("2026-11-24T13:30:00Z"),
                expirationDate = Instant.parse("2026-11-24T17:00:00Z"),
            )

        val TRAIN_3 =
            TrainSet(
                id = TrainSet.Id(Uuid.parse("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb3")),
                code = "TRAIN-2026-003",
                locomotiveId = 3,
                stationFrom = PLZEN,
                stationTo = BRNO,
                departureDate = Instant.parse("2026-12-13T08:00:00Z"),
                arrivalDate = Instant.parse("2026-12-13T14:00:00Z"),
                expirationDate = Instant.parse("2026-12-13T17:00:00Z"),
            )
    }
}
