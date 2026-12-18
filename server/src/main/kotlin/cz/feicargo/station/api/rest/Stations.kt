package cz.feicargo.station.api.rest

import cz.feicargo.commons.page.PageRequest
import io.ktor.resources.Resource
import kotlinx.serialization.Serializable

@Serializable
@Resource("/stations")
class Stations {
    @Serializable
    @Resource("/search")
    class Search(
        val parent: Stations = Stations(),
        val query: String? = null,
        val page: Int = 0,
        val size: Int = PageRequest.DEFAULT_SIZE,
    )
}
