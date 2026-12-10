package cz.feicargo.trainset.api.rest

import cz.feicargo.commons.page.PageRequest
import io.ktor.resources.Resource
import kotlinx.serialization.Serializable

@Serializable
@Resource("/train-sets")
class TrainSets {
    @Serializable
    @Resource("/search")
    class Search(
        val parent: TrainSets = TrainSets(),
        val page: Int = 0,
        val size: Int = PageRequest.DEFAULT_SIZE,
    )

    @Serializable
    @Resource("/{id}")
    class Detail(
        val parent: TrainSets = TrainSets(),
        val id: String,
    )

    @Serializable
    @Resource("/assemble")
    class Assemble(
        val parent: TrainSets = TrainSets(),
    )
}
