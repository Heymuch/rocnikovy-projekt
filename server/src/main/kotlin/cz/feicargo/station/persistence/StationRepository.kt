package cz.feicargo.station.persistence

import cz.feicargo.commons.page.Page
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.commons.persistence.Repository
import cz.feicargo.station.entity.Station

interface StationRepository : Repository.Read<Station> {
    suspend fun select(value: List<Station.Id>): List<Station>

    suspend fun search(
        query: String?,
        pageRequest: PageRequest,
    ): Page<Station>
}
