package cz.feicargo.cargotype.persistence

import cz.feicargo.cargotype.entity.CargoType

interface CargoTypeRepository {
    suspend fun selectAll(): List<CargoType>

    suspend fun selectById(id: CargoType.Id): CargoType?

    suspend fun selectById(ids: List<CargoType.Id>): List<CargoType>
}
