package cz.feicargo.locomotive.persistence.exposed

import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.r2dbc.select

class LocomotiveExposedRepository : LocomotiveRepository {
    private fun selectQuery() = LocomotiveTable.select(LocomotiveTable.columns)

    override suspend fun selectbyId(id: Locomotive.Id): Locomotive? =
        selectQuery()
            .where {
                LocomotiveTable.id eq id.value
            }.map(ResultRow::toLocomotive)
            .firstOrNull()

    override suspend fun selectById(ids: List<Locomotive.Id>): List<Locomotive> {
        if (ids.isEmpty()) return emptyList()
        return selectQuery()
            .where { LocomotiveTable.id inList ids.map(Locomotive.Id::value) }
            .map(ResultRow::toLocomotive)
            .toList()
    }

    override suspend fun selectAll(): List<Locomotive> =
        LocomotiveTable
            .select(LocomotiveTable.columns)
            .map(ResultRow::toLocomotive)
            .toList()
}
