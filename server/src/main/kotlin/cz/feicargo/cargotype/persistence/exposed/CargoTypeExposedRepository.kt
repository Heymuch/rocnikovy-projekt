package cz.feicargo.cargotype.persistence.exposed

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.cargotype.persistence.CargoTypeRepository
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.r2dbc.select

class CargoTypeExposedRepository : CargoTypeRepository {
    private fun selectQuery() = CargoTypeTable.select(CargoTypeTable.id, CargoTypeTable.name)

    override suspend fun select(): List<CargoType> =
        selectQuery()
            .map(ResultRow::toCargoType)
            .toList()

    override suspend fun <I> select(value: I): List<CargoType> =
        when (value) {
            is CargoType.Id -> selectById(value)
            else -> throw NotImplementedError()
        }

    private suspend fun selectById(id: CargoType.Id): List<CargoType> =
        CargoTypeTable
            .select(CargoTypeTable.columns)
            .where { CargoTypeTable.id eq id.value }
            .map(ResultRow::toCargoType)
            .toList()

    override suspend fun select(ids: List<CargoType.Id>): List<CargoType> {
        if (ids.isEmpty()) return emptyList()
        return selectQuery()
            .where { CargoTypeTable.id inList ids.map(CargoType.Id::value) }
            .map(ResultRow::toCargoType)
            .toList()
    }
}
