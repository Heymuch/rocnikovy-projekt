package cz.feicargo.user.api.rest.dto.response

import cz.feicargo.user.usecase.SearchUsersUseCase
import kotlinx.serialization.Serializable

@Serializable
data class UserOverviewDTO(
    val id: String,
    val name: String,
    val email: String,
    val isBlocked: Boolean,
    val ordersCount: Int,
    val totalSpent: Double,
    val lastActivityAt: String?,
)

fun SearchUsersUseCase.UserOverview.toDTO() =
    UserOverviewDTO(
        id = user.id.value.toString(),
        name = user.name.value,
        email = user.email.value,
        isBlocked = user.isBlocked,
        ordersCount = orderStats?.ordersCount ?: 0,
        totalSpent = orderStats?.totalSpent?.toDouble() ?: 0.0,
        lastActivityAt = orderStats?.lastActivityAt?.toString(),
    )

@Serializable
data class PaginatedUserResponseDTO(
    val items: List<UserOverviewDTO>,
    val page: Int,
    val size: Int,
    val totalCount: Long,
    val totalPages: Int,
)
