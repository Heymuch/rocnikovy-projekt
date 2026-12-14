package cz.feicargo.station.persistence

import cz.feicargo.commons.persistence.Repository
import cz.feicargo.station.entity.Station
import kotlin.uuid.Uuid

interface StationRepository : Repository.Read<Station> {
    suspend fun selectByIds(ids: List<Station.Id>): List<Station>

    suspend fun search(
        query: String?,
        page: Int,
        size: Int,
    ): Pair<List<Station>, Long>
}
