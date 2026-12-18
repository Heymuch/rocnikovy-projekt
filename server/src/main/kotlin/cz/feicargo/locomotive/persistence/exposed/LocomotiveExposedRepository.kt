package cz.feicargo.locomotive.persistence.exposed

import cz.feicargo.locomotive.entity.Locomotive
import cz.feicargo.locomotive.persistence.LocomotiveRepository
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.r2dbc.select

class LocomotiveExposedRepository : LocomotiveRepository {
    private fun selectQuery() = LocomotiveTable.select(LocomotiveTable.columns)

    override suspend fun <I> select(value: I): List<Locomotive> =
        when (value) {
            is Locomotive.Id -> selectById(value)
            else -> throw NotImplementedError()
        }

    override suspend fun select(ids: List<Locomotive.Id>): List<Locomotive> =
        selectQuery()
            .where {
                LocomotiveTable.id inList ids.map(Locomotive.Id::value)
            }.map(ResultRow::toLocomotive)
            .toList()

    override suspend fun select(): List<Locomotive> =
        selectQuery()
            .map(ResultRow::toLocomotive)
            .toList()

    private suspend fun selectById(id: Locomotive.Id): List<Locomotive> =
        selectQuery()
            .where {
                LocomotiveTable.id eq id.value
            }.map(ResultRow::toLocomotive)
            .toList()
}
