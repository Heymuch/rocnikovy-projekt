package cz.feicargo.cargotype.persistence

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.commons.persistence.Repository

interface CargoTypeRepository : Repository.Read<CargoType> {
    suspend fun select(ids: List<CargoType.Id>): List<CargoType>
}
