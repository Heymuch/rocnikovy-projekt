package cz.feicargo.util

import cz.feicargo.cargotype.entity.CargoType
import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.order.service.OrderCalculationResult
import cz.feicargo.order.service.OrderCalculationService
import cz.feicargo.route.service.RouteService
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import cz.feicargo.user.service.KeycloakException
import cz.feicargo.user.service.KeycloakUserService
import java.math.BigDecimal
import java.time.Instant
import kotlin.uuid.Uuid

class FakeRouteService(
    private val route: List<Uuid> = emptyList(),
    private val lengthKm: Double = 360.0,
) : RouteService {
    override suspend fun findRoute(
        from: Uuid,
        to: Uuid,
    ): List<Uuid> = route

    override suspend fun calculateRouteLengthKm(routeNodes: List<Uuid>): Double = lengthKm
}

class FakeOrderCalculationService(
    private val transactions: FakeTransactionManager,
    private val result: OrderCalculationResult = sampleCalculation(),
) : OrderCalculationService {
    var callCount = 0
        private set

    var duringCalculation: () -> Unit = {}

    override suspend fun calculate(
        stationFrom: Uuid,
        stationTo: Uuid,
        cargoTypeId: CargoType.Id,
        volume: Double,
        weight: Double,
    ): OrderCalculationResult {
        transactions.requireInactive()
        callCount++
        duringCalculation()
        return result
    }
}

class RecordingEmailNotificationService(
    private val transactions: FakeTransactionManager,
) : EmailNotificationService {
    enum class Type { CREATED, UPDATED, CANCELLED, CONFIRMED, IN_TRANSIT, DELIVERED, EXPIRED }

    data class Notification(
        val type: Type,
        val user: User,
        val order: Order,
        val stationFromName: String?,
        val stationToName: String?,
        val routeLengthKm: Double? = null,
        val trainSet: TrainSet? = null,
        val finalTotalPrice: BigDecimal? = null,
        val loadDate: Instant? = null,
        val unloadDate: Instant? = null,
        val expirationReason: OrderExpirationReason? = null,
    )

    val sent = mutableListOf<Notification>()

    private fun record(notification: Notification) {
        transactions.requireInactive()
        sent += notification
    }

    override fun sendOrderCreated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    ) = record(Notification(Type.CREATED, user, order, stationFromName, stationToName, routeLengthKm))

    override fun sendOrderUpdated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    ) = record(Notification(Type.UPDATED, user, order, stationFromName, stationToName, routeLengthKm))

    override fun sendOrderCancelled(
        user: User,
        order: Order,
        stationFromName: String?,
        stationToName: String?,
    ) = record(Notification(Type.CANCELLED, user, order, stationFromName, stationToName))

    override fun sendOrderConfirmed(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
        finalTotalPrice: BigDecimal,
        loadDate: Instant,
        unloadDate: Instant,
    ) = record(
        Notification(
            type = Type.CONFIRMED,
            user = user,
            order = order,
            stationFromName = stationFromName,
            stationToName = stationToName,
            trainSet = trainSet,
            finalTotalPrice = finalTotalPrice,
            loadDate = loadDate,
            unloadDate = unloadDate,
        ),
    )

    override fun sendOrderInTransit(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    ) = record(Notification(Type.IN_TRANSIT, user, order, stationFromName, stationToName, trainSet = trainSet))

    override fun sendOrderDelivered(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    ) = record(Notification(Type.DELIVERED, user, order, stationFromName, stationToName, trainSet = trainSet))

    override fun sendOrderExpired(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        reason: OrderExpirationReason,
    ) = record(Notification(Type.EXPIRED, user, order, stationFromName, stationToName, expirationReason = reason))
}

class FakeKeycloakUserService(
    private val transactions: FakeTransactionManager,
    vararg enabledStates: Pair<User, Boolean>,
) : KeycloakUserService {
    private val states = enabledStates.associateTo(mutableMapOf()) { (user, enabled) -> user.id.value to enabled }

    var isAvailable = true

    val updatedIds = mutableListOf<Uuid>()
    val loggedOutIds = mutableListOf<Uuid>()

    fun isEnabled(user: User): Boolean? = states[user.id.value]

    override suspend fun setUserEnabled(
        userId: Uuid,
        enabled: Boolean,
    ): Boolean {
        requireAvailable()
        updatedIds += userId
        if (userId !in states) return false
        states[userId] = enabled
        return true
    }

    override suspend fun logoutUser(userId: Uuid) {
        requireAvailable()
        loggedOutIds += userId
    }

    override suspend fun getEnabledStates(): Map<Uuid, Boolean> {
        requireAvailable()
        return states.toMap()
    }

    private fun requireAvailable() {
        transactions.requireInactive()
        if (!isAvailable) throw KeycloakException("Keycloak is not available.")
    }
}
