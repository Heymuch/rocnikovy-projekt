package cz.feicargo.locomotive.persistence

import cz.feicargo.commons.persistence.Repository
import cz.feicargo.locomotive.entity.Locomotive

interface LocomotiveRepository : Repository.Read<Locomotive> {
    suspend fun select(ids: List<Locomotive.Id>): List<Locomotive>
}
