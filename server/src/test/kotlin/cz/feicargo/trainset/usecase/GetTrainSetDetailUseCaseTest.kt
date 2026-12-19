package cz.feicargo.trainset.usecase

import cz.feicargo.commons.usecase.Include
import cz.feicargo.order.entity.Order
import cz.feicargo.trainset.usecase.GetTrainSetDetailUseCase.Result
import cz.feicargo.util.FakeRouteService
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryCargoTypeRepository
import cz.feicargo.util.InMemoryLocomotiveRepository
import cz.feicargo.util.InMemoryOrderRepository
import cz.feicargo.util.InMemoryRailwayNodeRepository
import cz.feicargo.util.InMemoryStationRepository
import cz.feicargo.util.InMemoryTrainSetRepository
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.InMemoryWagonRepository
import cz.feicargo.util.SAMPLE_NODE
import cz.feicargo.util.SampleCargoType
import cz.feicargo.util.SampleLocomotive
import cz.feicargo.util.SampleStation
import cz.feicargo.util.SampleUser
import cz.feicargo.util.SampleWagon
import cz.feicargo.util.sampleOrder
import cz.feicargo.util.sampleTrainSet
import kotlinx.coroutines.runBlocking
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.uuid.Uuid

class GetTrainSetDetailUseCaseTest {
    private val trainSet = sampleTrainSet()
    private val route = listOf(trainSet.stationFrom, SAMPLE_NODE, trainSet.stationTo)
    private val first = sampleOrder(trainSetId = trainSet.id.value, wagonCount = 6)
    private val second = sampleOrder(user = SampleUser.RON, trainSetId = trainSet.id.value, wagonCount = 4)

    @Test
    fun `return train set with its orders, customers and route`() =
        runBlocking<Unit> {
            val detail = getDetail(first, second, sampleOrder())

            assertEquals(trainSet, detail.trainSet)
            assertEquals(listOf(first, second), detail.orders)
            assertEquals(setOf(SampleUser.HARRY, SampleUser.RON), detail.usersById.values.toSet())
            assertEquals(route, detail.route)
            assertEquals(360.0, detail.routeLengthKm)
            assertNull(detail.relations)
        }

    @Test
    fun `sum wagons and prices of orders`() =
        runBlocking<Unit> {
            getDetail(first, second.copy(totalPrice = BigDecimal("0.50")), second.copy(cargo = null)).also { detail ->
                assertEquals(6, detail.totalWagons)
                assertEquals(BigDecimal("196188.00"), detail.totalPrice)
            }
            getDetail().also { detail ->
                assertEquals(0, detail.totalWagons)
                assertEquals(BigDecimal.ZERO, detail.totalPrice)
            }
        }

    @Test
    fun `load requested relations`() =
        runBlocking<Unit> {
            val relations = getDetail(first, second, includes = Include.entries.toSet()).relations

            assertEquals(listOf(SampleLocomotive.TRAXX), relations?.locomotives)
            assertEquals(listOf(SampleWagon.EAOS), relations?.wagons)
            assertEquals(listOf(SampleCargoType.COAL), relations?.cargoTypes)
            assertEquals(listOf(SampleStation.PRAHA, SampleStation.OSTRAVA), relations?.stations)
            assertEquals(route, relations?.railwayNodes?.map { it.id.value })
        }

    @Test
    fun `load stations of train set without orders`() =
        runBlocking<Unit> {
            assertEquals(
                TrainSetRelations(stations = listOf(SampleStation.PRAHA, SampleStation.OSTRAVA)),
                getDetail(includes = setOf(Include.STATION)).relations,
            )
        }

    @Test
    fun `return not found for unknown train set`() =
        runBlocking<Unit> {
            assertEquals(Result.NotFound, invoke(emptyArray(), Uuid.random(), emptySet()))
        }

    private suspend fun getDetail(
        vararg orders: Order,
        includes: Set<Include> = emptySet(),
    ): TrainSetDetail = assertIs<Result.Success>(invoke(arrayOf(*orders), trainSet.id.value, includes)).detail

    private suspend fun invoke(
        orders: Array<Order>,
        trainSetId: Uuid,
        includes: Set<Include>,
    ): Result {
        val transactions = FakeTransactionManager()
        val useCase =
            GetTrainSetDetailUseCase(
                trainSetRepository = InMemoryTrainSetRepository(transactions, trainSet),
                orderRepository = InMemoryOrderRepository(transactions, *orders),
                userRepository = InMemoryUserRepository(transactions, SampleUser.HARRY, SampleUser.RON),
                stationRepository = InMemoryStationRepository(transactions),
                locomotiveRepository = InMemoryLocomotiveRepository(transactions),
                wagonRepository = InMemoryWagonRepository(transactions),
                cargoTypeRepository = InMemoryCargoTypeRepository(transactions),
                routeService = FakeRouteService(route),
                railwayNodeRepository = InMemoryRailwayNodeRepository(transactions),
                transactionManager = transactions,
            )
        return useCase(GetTrainSetDetailUseCase.Context(trainSetId, includes))
    }
}
