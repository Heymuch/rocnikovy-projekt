package cz.feicargo.route.service.implementation

import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.route.persistence.RailwayGraphRepository
import cz.feicargo.route.service.RouteService
import kotlin.math.round
import kotlin.uuid.Uuid

/**
 * Hledání trasy a výpočet její délky nad železničním grafem v PostgreSQL (pgRouting).
 */
class RoutePostgresService(
    private val railwayGraphRepository: RailwayGraphRepository,
    private val transactionManager: TransactionManager,
) : RouteService {
    override suspend fun findRoute(
        from: Uuid,
        to: Uuid,
    ): List<Uuid> =
        transactionManager.newTransaction {
            railwayGraphRepository.findShortestPath(from, to)
        }

    override suspend fun calculateRouteLengthKm(routeNodes: List<Uuid>): Double {
        if (routeNodes.size < 2) return 0.0

        val edges =
            transactionManager.newTransaction {
                railwayGraphRepository.selectEdgesBetweenNodes(routeNodes.distinct())
            }

        val distanceMap =
            buildMap {
                edges.forEach { edge ->
                    put(edge.nodeAId to edge.nodeBId, edge.distanceMeters)
                    put(edge.nodeBId to edge.nodeAId, edge.distanceMeters)
                }
            }

        val totalMeters =
            routeNodes.zipWithNext().sumOf { (from, to) ->
                distanceMap[from to to] ?: 0
            }

        return round(totalMeters / 10.0) / 100.0
    }
}
