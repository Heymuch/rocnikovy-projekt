package cz.feicargo.user.usecase

import cz.feicargo.commons.page.Page
import cz.feicargo.commons.page.PageRequest
import cz.feicargo.commons.persistence.TransactionManager
import cz.feicargo.commons.usecase.UseCase
import cz.feicargo.order.persistence.OrderRepository
import cz.feicargo.order.persistence.UserOrderStats
import cz.feicargo.user.entity.User
import cz.feicargo.user.persistence.UserRepository
import kotlin.uuid.Uuid

class SearchUsersUseCase(
    private val userRepository: UserRepository,
    private val orderRepository: OrderRepository,
    private val transactionManager: TransactionManager,
) : UseCase<SearchUsersUseCase.Context, SearchUsersUseCase.Result> {
    data class Context(
        val pageRequest: PageRequest,
        val currentUserId: Uuid,
    ) : UseCase.Context

    /** Uživatel se statistikou objednávek (`null`, pokud žádné nemá). */
    data class UserOverview(
        val user: User,
        val orderStats: UserOrderStats?,
    )

    data class Result(
        val page: Page<UserOverview>,
    ) : UseCase.Result

    override suspend fun invoke(context: Context): Result =
        transactionManager.newTransaction {
            val (users, totalCount) =
                userRepository.search(
                    page = context.pageRequest.page,
                    size = context.pageRequest.size,
                    excludeUserId = context.currentUserId,
                )
            val statsByUserId = orderRepository.selectUserStats(users.map { it.id.value })

            Result(
                Page(
                    items = users.map { UserOverview(it, statsByUserId[it.id.value]) },
                    request = context.pageRequest,
                    totalCount = totalCount,
                ),
            )
        }
}
