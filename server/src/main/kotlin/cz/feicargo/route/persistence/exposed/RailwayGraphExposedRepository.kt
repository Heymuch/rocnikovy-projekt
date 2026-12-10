package cz.feicargo.route.persistence.exposed

import cz.feicargo.route.entity.RailwayEdge
import cz.feicargo.route.persistence.RailwayGraphRepository
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.UuidColumnType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.statements.StatementType
import org.jetbrains.exposed.v1.r2dbc.select
import org.jetbrains.exposed.v1.r2dbc.transactions.TransactionManager
import java.util.UUID
import kotlin.uuid.Uuid
import kotlin.uuid.toKotlinUuid

class RailwayGraphExposedRepository : RailwayGraphRepository {
    private fun selectQuery() = RailwayGraphTable.select(RailwayGraphTable.columns)

    override suspend fun selectEdgesBetweenNodes(nodeIds: List<Uuid>): List<RailwayEdge> {
        if (nodeIds.size < 2) return emptyList()
        return selectQuery()
            .where { (RailwayGraphTable.nodeAId inList nodeIds) and (RailwayGraphTable.nodeBId inList nodeIds) }
            .map(ResultRow::toRailwayEdge)
            .toList()
    }

    override suspend fun findShortestPath(
        from: Uuid,
        to: Uuid,
    ): List<Uuid> =
        TransactionManager
            .current()
            .exec(
                stmt = """select "node_id" from "find_shortest_path"(?, ?) order by "seq"""",
                args = listOf(UuidColumnType() to from, UuidColumnType() to to),
                explicitStatementType = StatementType.SELECT,
            ) { row ->
                row.get("node_id", UUID::class.java)?.toKotlinUuid()
            }?.filterNotNull()
            ?.toList()
            .orEmpty()
}
