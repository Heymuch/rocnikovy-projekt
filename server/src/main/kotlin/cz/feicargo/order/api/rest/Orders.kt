package cz.feicargo.order.api.rest

import cz.feicargo.commons.page.PageRequest
import io.ktor.resources.Resource
import kotlinx.serialization.Serializable

@Serializable
@Resource("/orders")
class Orders {
    @Serializable
    @Resource("/search")
    class Search(
        val parent: Orders = Orders(),
        val page: Int = 0,
        val size: Int = PageRequest.DEFAULT_SIZE,
        val userId: String? = null,
    )

    @Serializable
    @Resource("/{id}")
    class ById(
        val parent: Orders = Orders(),
        val id: String,
    )

    @Serializable
    @Resource("/{id}/cancel")
    class Cancel(
        val parent: Orders = Orders(),
        val id: String,
    )

    @Serializable
    @Resource("/calculate")
    class Calculate(
        val parent: Orders = Orders(),
    )
}
