package cz.feicargo.route.persistence.exposed

import cz.feicargo.route.entity.RailwayEdge
import cz.feicargo.route.persistence.RailwayGraphRepository
import cz.feicargo.util.ExposedRepositoryTest
import org.jetbrains.exposed.v1.r2dbc.insert
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class RailwayGraphExposedRepositoryTest : ExposedRepositoryTest() {
    private val repository: RailwayGraphRepository = RailwayGraphExposedRepository()

    @Test
    fun `select edges between nodes`() =
        repositoryTest {
            insertGraph()

            repository.selectEdgesBetweenNodes(listOf(A, B, C)).also { result ->
                assertEquals(setOf(EDGE_AB, EDGE_CB, EDGE_AC), result.toSet())
            }
        }

    @Test
    fun `select only edges with both nodes in list`() =
        repositoryTest {
            insertGraph()

            repository.selectEdgesBetweenNodes(listOf(A, B, ISOLATED)).also { result ->
                assertEquals(listOf(EDGE_AB), result)
            }
        }

    @Test
    fun `select no edges for less than two nodes`() =
        repositoryTest {
            insertGraph()

            assertTrue(repository.selectEdgesBetweenNodes(emptyList()).isEmpty())
            assertTrue(repository.selectEdgesBetweenNodes(listOf(A)).isEmpty())
        }

    @Test
    fun `find shortest path by distance instead of number of edges`() =
        repositoryTest {
            insertGraph()

            assertEquals(listOf(A, B, C), repository.findShortestPath(A, C))
        }

    @Test
    fun `find shortest path in opposite direction`() =
        repositoryTest {
            insertGraph()

            assertEquals(listOf(C, B, A), repository.findShortestPath(C, A))
        }

    @Test
    fun `find path from node to itself`() =
        repositoryTest {
            insertGraph()

            assertEquals(listOf(A), repository.findShortestPath(A, A))
        }

    @Test
    fun `find no path to unconnected node`() =
        repositoryTest {
            insertGraph()

            assertTrue(repository.findShortestPath(A, ISOLATED).isEmpty())
        }

    @Test
    fun `find no path to unknown node`() =
        repositoryTest {
            insertGraph()

            assertTrue(repository.findShortestPath(A, Uuid.NIL).isEmpty())
        }

    /** Vloží malý graf oddělený od skutečné sítě: přímá hrana A–C je delší než cesta přes B. */
    private suspend fun insertGraph() {
        listOf(A, B, C, ISOLATED).forEach { nodeId ->
            RailwayNodeTable.insert {
                it[id] = nodeId
                it[latitude] = 0.0
                it[longitude] = 0.0
            }
        }
        listOf(EDGE_AB, EDGE_CB, EDGE_AC).forEach { edge ->
            RailwayGraphTable.insert {
                it[nodeAId] = edge.nodeAId
                it[nodeBId] = edge.nodeBId
                it[distance] = edge.distanceMeters
            }
        }
    }

    private companion object {
        val A = Uuid.parse("00000000-0000-4000-8000-00000000000a")
        val B = Uuid.parse("00000000-0000-4000-8000-00000000000b")
        val C = Uuid.parse("00000000-0000-4000-8000-00000000000c")
        val ISOLATED = Uuid.parse("00000000-0000-4000-8000-00000000000d")

        // Hrana B–C je záměrně uložená opačně, graf je neorientovaný
        val EDGE_AB = RailwayEdge(A, B, 100)
        val EDGE_CB = RailwayEdge(C, B, 150)
        val EDGE_AC = RailwayEdge(A, C, 1000)
    }
}
