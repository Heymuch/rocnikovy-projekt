package cz.feicargo.route.service.implementation

import cz.feicargo.route.entity.RailwayEdge
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryRailwayGraphRepository
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class RoutePostgresServiceTest {
    private val a = Uuid.random()
    private val b = Uuid.random()
    private val c = Uuid.random()

    private val edges = listOf(RailwayEdge(a, b, 12_000), RailwayEdge(c, b, 346), RailwayEdge(a, c, 99_000))

    @Test
    fun `find route in railway graph`() =
        runBlocking<Unit> {
            val transactions = FakeTransactionManager()
            val repository = InMemoryRailwayGraphRepository(transactions, shortestPath = listOf(a, b, c))

            assertEquals(listOf(a, b, c), RoutePostgresService(repository, transactions).findRoute(a, c))
        }

    @Test
    fun `sum lengths of consecutive edges regardless of their direction`() =
        runBlocking<Unit> {
            // 12 346 m; hrana mezi A a C na trase není
            assertEquals(12.35, routeLength(a, b, c))
            assertEquals(12.35, routeLength(c, b, a))
        }

    @Test
    fun `count edge for every pass`() =
        runBlocking<Unit> {
            assertEquals(36.0, routeLength(a, b, a, b))
        }

    @Test
    fun `return zero length without query when route has no edges`() =
        runBlocking<Unit> {
            val transactions = FakeTransactionManager()
            val repository = InMemoryRailwayGraphRepository(transactions, edges)
            val service = RoutePostgresService(repository, transactions)

            assertEquals(0.0, service.calculateRouteLengthKm(emptyList()))
            assertEquals(0.0, service.calculateRouteLengthKm(listOf(a)))
            assertEquals(0, repository.edgeQueryCount)
        }

    private suspend fun routeLength(vararg nodes: Uuid): Double {
        val transactions = FakeTransactionManager()
        return RoutePostgresService(InMemoryRailwayGraphRepository(transactions, edges), transactions)
            .calculateRouteLengthKm(nodes.asList())
    }
}
