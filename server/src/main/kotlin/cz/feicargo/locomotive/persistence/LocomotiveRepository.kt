package cz.feicargo.locomotive.persistence

import cz.feicargo.locomotive.entity.Locomotive

interface LocomotiveRepository {
    suspend fun selectbyId(id: Locomotive.Id): Locomotive?

    suspend fun selectById(ids: List<Locomotive.Id>): List<Locomotive>

    suspend fun selectAll(): List<Locomotive>
}
