package cz.feicargo.order.usecase

import cz.feicargo.commons.page.Page
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.Include
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.order.entity.Order
import cz.feicargo.order.persistence.OrderRepository
import kotlin.uuid.Uuid

class SearchOrdersUseCase(
    private val orderRepository: OrderRepository,
    private val relationsLoader: OrderRelationsLoader,
    private val transactionManager: TransactionManager,
) : UseCase<SearchOrdersUseCase.Context, SearchOrdersUseCase.Result> {
    data class Context(
        val pageRequest: PageRequest,
        val userId: Uuid?,
        val includes: Set<Include>,
    ) : UseCase.Context

    data class Result(
        val page: Page<Order>,
        val relations: OrderRelations?,
    ) : UseCase.Result

    override suspend fun invoke(context: Context): Result =
        transactionManager.newTransaction {
            val (orders, totalCount) =
                orderRepository.search(
                    page = context.pageRequest.page,
                    size = context.pageRequest.size,
                    userId = context.userId,
                )

            Result(
                page = Page(orders, context.pageRequest, totalCount),
                relations = relationsLoader.load(orders, context.includes intersect SUPPORTED_INCLUDES),
            )
        }

    private companion object {
        val SUPPORTED_INCLUDES = setOf(Include.TRAIN_SET, Include.CARGO_TYPE, Include.STATION, Include.USER)
    }
}
