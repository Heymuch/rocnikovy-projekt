package cz.feicargo.order.usecase

import cz.feicargo.commons.usecase.Include
import cz.feicargo.order.entity.Order
import cz.feicargo.util.FakeTransactionManager
import cz.feicargo.util.InMemoryCargoTypeRepository
import cz.feicargo.util.InMemoryRailwayNodeRepository
import cz.feicargo.util.InMemoryStationRepository
import cz.feicargo.util.InMemoryTrainSetRepository
import cz.feicargo.util.InMemoryUserRepository
import cz.feicargo.util.InMemoryWagonRepository
import cz.feicargo.util.SampleCargoType
import cz.feicargo.util.SampleStation
import cz.feicargo.util.SampleUser
import cz.feicargo.util.SampleWagon
import cz.feicargo.util.sampleOrder
import cz.feicargo.util.sampleTrainSet
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OrderRelationsLoaderTest {
    private val trainSet = sampleTrainSet()

    @Test
    fun `load nothing without orders or includes`() =
        runBlocking<Unit> {
            assertNull(load(emptyList(), setOf(Include.STATION)))
            assertNull(load(listOf(sampleOrder()), emptySet()))
        }

    @Test
    fun `load only requested relations`() =
        runBlocking<Unit> {
            val orders = listOf(sampleOrder(trainSetId = trainSet.id.value))

            mapOf(
                Include.TRAIN_SET to OrderRelations(trainSets = listOf(trainSet)),
                Include.CARGO_TYPE to OrderRelations(cargoTypes = listOf(SampleCargoType.COAL)),
                Include.STATION to OrderRelations(stations = listOf(SampleStation.PRAHA, SampleStation.OSTRAVA)),
                Include.WAGON to OrderRelations(wagons = listOf(SampleWagon.EAOS)),
                Include.USER to OrderRelations(users = listOf(SampleUser.HARRY)),
                // Objednávka lokomotivu nemá, je až u vlakové soupravy
                Include.LOCOMOTIVE to OrderRelations(),
            ).forEach { (include, relations) -> assertEquals(relations, load(orders, setOf(include)), include.key) }
        }

    @Test
    fun `load every relation shared by more orders only once`() =
        runBlocking<Unit> {
            val order = sampleOrder(trainSetId = trainSet.id.value)
            val relations = load(listOf(order, sampleOrder()), Include.entries.toSet())

            assertEquals(listOf(SampleUser.HARRY), relations?.users)
            assertEquals(order.route?.route, relations?.railwayNodes?.map { it.id.value })
        }

    @Test
    fun `return empty lists for orders without route and cargo`() =
        runBlocking<Unit> {
            val order = sampleOrder().copy(route = null, cargo = null)

            assertEquals(
                OrderRelations(
                    trainSets = emptyList(),
                    cargoTypes = emptyList(),
                    stations = emptyList(),
                    wagons = emptyList(),
                    users = listOf(SampleUser.HARRY),
                    railwayNodes = emptyList(),
                ),
                load(listOf(order), Include.entries.toSet()),
            )
        }

    private suspend fun load(
        orders: List<Order>,
        includes: Set<Include>,
    ): OrderRelations? {
        val transactions = FakeTransactionManager()
        val loader =
            OrderRelationsLoader(
                trainSetRepository = InMemoryTrainSetRepository(transactions, trainSet, sampleTrainSet()),
                cargoTypeRepository = InMemoryCargoTypeRepository(transactions),
                stationRepository = InMemoryStationRepository(transactions),
                wagonRepository = InMemoryWagonRepository(transactions),
                userRepository = InMemoryUserRepository(transactions, SampleUser.HARRY, SampleUser.RON),
                railwayNodeRepository = InMemoryRailwayNodeRepository(transactions),
            )
        return transactions.newTransaction { loader.load(orders, includes) }
    }
}
