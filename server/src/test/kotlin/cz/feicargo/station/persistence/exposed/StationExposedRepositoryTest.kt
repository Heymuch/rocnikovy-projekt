package cz.feicargo.station.persistence.exposed

import cz.feicargo.commons.page.PageRequest
import cz.feicargo.station.entity.Station
import cz.feicargo.station.persistence.StationRepository
import cz.feicargo.util.ExposedRepositoryTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class StationExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: StationRepository = StationExposedRepository()

    @Test
    fun `select all stations`() =
        repositoryTest {
            repository.select().also { result ->
                assertEquals(STATION_COUNT, result.size)
                assertEquals(STATION_COUNT, result.map { it.id }.toSet().size)
            }
        }

    @Test
    fun `select one station by ID`() =
        repositoryTest {
            repository.select(PLZEN_HL_N.id).also { result ->
                assertEquals(listOf(PLZEN_HL_N), result)
            }
        }

    @Test
    fun `select no station by invalid ID`() =
        repositoryTest {
            repository.select(Station.Id(Uuid.NIL)).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `select more stations by ID`() =
        repositoryTest {
            val ids =
                listOf(
                    PLZEN_HL_N.id,
                    PARDUBICE_HL_N.id,
                    Station.Id(Uuid.NIL),
                )

            repository.select(ids).also { result ->
                assertEquals(setOf(PLZEN_HL_N, PARDUBICE_HL_N), result.toSet())
            }
        }

    @Test
    fun `select no stations by empty ID list`() =
        repositoryTest {
            repository.select(emptyList<Station.Id>()).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `select stations by fulltext without diacritics and with prefix`() =
        repositoryTest {
            repository.select("plzen").also { result ->
                assertEquals(
                    setOf("Plzeň hlavní nádraží", "Plzeň-Křimice", "Starý Plzenec"),
                    result.map { it.name.value }.toSet(),
                )
            }
        }

    @Test
    fun `select stations by fulltext with more words`() =
        repositoryTest {
            repository.select("Plzeň hl").also { result ->
                assertEquals(listOf(PLZEN_HL_N), result)
            }
        }

    @Test
    fun `select no stations by fulltext without letters or digits`() =
        repositoryTest {
            repository.select(" -&|! ").also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `search first page of all stations`() =
        repositoryTest {
            val pageRequest = PageRequest(page = 0, size = 10)

            repository.search(null, pageRequest).also { result ->
                assertEquals(pageRequest, result.request)
                assertEquals(STATION_COUNT.toLong(), result.totalCount)
                assertEquals(repository.select().take(10), result.items)
            }
        }

    @Test
    fun `search last page of all stations`() =
        repositoryTest {
            val pageRequest = PageRequest(page = STATION_COUNT / 10, size = 10)

            repository.search("   ", pageRequest).also { result ->
                assertEquals(STATION_COUNT.toLong(), result.totalCount)
                assertEquals(STATION_COUNT % 10, result.items.size)
            }
        }

    @Test
    fun `search following page of all stations`() =
        repositoryTest {
            repository.search(null, PageRequest(page = 1, size = 5)).also { result ->
                assertEquals(repository.select().subList(5, 10), result.items)
            }
        }

    @Test
    fun `search stations by fulltext`() =
        repositoryTest {
            val pageRequest = PageRequest(page = 0, size = 2)

            repository.search("plzen", pageRequest).also { result ->
                assertEquals(3, result.totalCount)
                assertEquals(2, result.items.size)
                assertEquals(2, result.totalPages)
            }
        }

    @Test
    fun `search stations by fulltext with exact match`() =
        repositoryTest {
            repository.search("pardubice hlavni", PageRequest()).also { result ->
                assertEquals(1, result.totalCount)
                assertEquals(listOf(PARDUBICE_HL_N), result.items)
            }
        }

    @Test
    fun `search no stations by unknown fulltext`() =
        repositoryTest {
            repository.search("neexistujicistanice", PageRequest()).also { result ->
                assertEquals(0, result.totalCount)
                assertTrue(result.items.isEmpty())
            }
        }

    @Test
    fun `search no stations by fulltext without letters or digits`() =
        repositoryTest {
            repository.search("-&|!", PageRequest()).also { result ->
                assertEquals(0, result.totalCount)
                assertTrue(result.items.isEmpty())
            }
        }

    @Test
    fun `reject select by unsupported value`() =
        repositoryTest {
            assertFailsWith<NotImplementedError> { repository.select(1.5) }
        }

    private companion object {
        // Počet stanic v migraci V01_00_30__insert_stations.sql
        const val STATION_COUNT = 1119

        val PLZEN_HL_N =
            Station(
                id = Station.Id(Uuid.parse("b10d209e-664a-5099-83dd-51fc78566e34")),
                name = Station.Name("Plzeň hlavní nádraží"),
            )

        val PARDUBICE_HL_N =
            Station(
                id = Station.Id(Uuid.parse("69fc8ac3-3141-5781-943c-7f9415eae880")),
                name = Station.Name("Pardubice hlavní nádraží"),
            )
    }
}
