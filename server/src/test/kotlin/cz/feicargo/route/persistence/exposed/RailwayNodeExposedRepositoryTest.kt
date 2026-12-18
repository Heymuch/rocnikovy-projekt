package cz.feicargo.route.persistence.exposed

import cz.feicargo.route.entity.RailwayNode
import cz.feicargo.route.persistence.RailwayNodeRepository
import cz.feicargo.util.ExposedRepositoryTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class RailwayNodeExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: RailwayNodeRepository = RailwayNodeExposedRepository()

    @Test
    fun `select nodes by ID`() =
        repositoryTest {
            repository.selectByIds(listOf(NODE_A.id.value, NODE_B.id.value, Uuid.NIL)).also { result ->
                assertEquals(setOf(NODE_A, NODE_B), result.toSet())
            }
        }

    @Test
    fun `select no nodes by invalid ID`() =
        repositoryTest {
            repository.selectByIds(listOf(Uuid.NIL)).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    @Test
    fun `select no nodes by empty ID list`() =
        repositoryTest {
            repository.selectByIds(emptyList()).also { result ->
                assertTrue(result.isEmpty())
            }
        }

    // Uzly z migrace V01_00_10__insert_railway_nodes.sql
    private companion object {
        val NODE_A =
            RailwayNode(
                id = RailwayNode.Id(Uuid.parse("39e303e7-a656-5105-8895-3d93a76d27a2")),
                latitude = 49.1434748,
                longitude = 16.8245893,
            )

        val NODE_B =
            RailwayNode(
                id = RailwayNode.Id(Uuid.parse("f1ad82cb-9a2a-5300-89ee-4a5a36c33988")),
                latitude = 49.1443318,
                longitude = 16.8245509,
            )
    }
}
