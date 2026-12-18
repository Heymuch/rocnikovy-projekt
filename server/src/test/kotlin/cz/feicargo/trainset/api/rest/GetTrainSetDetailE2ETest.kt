package cz.feicargo.trainset.api.rest

import cz.feicargo.cargotype.api.rest.dto.CargoTypeDTO
import cz.feicargo.trainset.api.rest.dto.response.TrainSetDetailResponseDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestOrder
import cz.feicargo.util.TestStation
import cz.feicargo.util.TestTrainSet
import cz.feicargo.util.TestUser
import cz.feicargo.util.UNKNOWN_ID
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GetTrainSetDetailE2ETest : E2ETest() {
    @Test
    fun `return train set with its orders, customers and route`() =
        e2eTest { client ->
            val response = client.getDetail(TestTrainSet.SHARED)

            assertEquals(HttpStatusCode.OK, response.status)
            response.body<TrainSetDetailResponseDTO>().also { detail ->
                assertEquals(TestTrainSet.SHARED, detail.id)
                assertEquals("TRAIN-2026-002", detail.code)
                assertEquals(TestStation.PRAHA, detail.stationFromId)
                assertEquals(TestStation.OSTRAVA, detail.stationToId)
                assertEquals("2026-12-09T06:00:00Z", detail.departureDate)
                assertEquals("2026-12-09T12:30:00Z", detail.arrivalDate)
                assertEquals("2026-12-09T16:00:00Z", detail.expirationDate)

                // Součty za obě objednávky: 2 + 2 vagóny, 34 800 + 26 900 Kč
                assertEquals(4, detail.totalWagons)
                assertEquals(61700.0, detail.totalPrice)
                assertEquals(
                    mapOf(
                        TestOrder.HARRY_IN_TRANSIT to TestUser.CUSTOMER.email,
                        TestOrder.RON_IN_TRANSIT to TestUser.OTHER_CUSTOMER.email,
                    ),
                    detail.orders.associate { it.order.id to it.user.email },
                )

                assertEquals(TestStation.PRAHA, detail.route.first())
                assertEquals(TestStation.OSTRAVA, detail.route.last())
                // Praha – Ostrava má po železnici přibližně 350 km
                assertTrue(detail.routeLengthKm in 330.0..380.0)
                assertNull(detail.extend)
            }
        }

    @Test
    fun `return requested related data`() =
        e2eTest { client ->
            val response =
                client.getDetail(
                    TestTrainSet.SHARED,
                    includes = arrayOf("locomotive", "wagon", "station", "cargoType", "railwayNode"),
                )

            assertEquals(HttpStatusCode.OK, response.status)
            val detail = response.body<TrainSetDetailResponseDTO>()
            assertNotNull(detail.extend).also { extend ->
                assertEquals(listOf("Siemens Vectron MS"), extend.locomotives?.map { it.name })
                assertEquals(setOf("Eaos", "Tadns"), extend.wagons?.map { it.name }?.toSet())
                assertEquals(
                    setOf(CargoTypeDTO(2, "COAL"), CargoTypeDTO(4, "BULK_MATERIALS")),
                    extend.cargoTypes?.toSet(),
                )
                // Koncové stanice vlaku i stanice jednotlivých objednávek
                assertEquals(
                    setOf(TestStation.PRAHA, TestStation.BRNO, TestStation.OSTRAVA),
                    extend.stations?.map { it.id.toString() }?.toSet(),
                )
                assertEquals(detail.route.toSet(), extend.railwayNodes?.map { it.id }?.toSet())
            }
        }

    @Test
    fun `return only those related data which were requested`() =
        e2eTest { client ->
            val detail =
                client.getDetail(TestTrainSet.SHARED, includes = arrayOf("locomotive")).body<TrainSetDetailResponseDTO>()

            assertNotNull(detail.extend).also { extend ->
                assertEquals(1, extend.locomotives?.size)
                assertNull(extend.wagons)
                assertNull(extend.stations)
                assertNull(extend.cargoTypes)
                assertNull(extend.railwayNodes)
            }
        }

    @Test
    fun `return not found for unknown train set`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.NotFound, client.getDetail(UNKNOWN_ID).status)
        }

    @Test
    fun `reject invalid train set ID`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.BadRequest, client.getDetail("abc").status)
        }

    @Test
    fun `reject customer`() =
        e2eTest { client ->
            assertEquals(
                HttpStatusCode.Forbidden,
                client.getDetail(TestTrainSet.SHARED, user = TestUser.CUSTOMER).status,
            )
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.get("$URL/${TestTrainSet.SHARED}").status)
        }

    private suspend fun HttpClient.getDetail(
        id: String,
        user: TestUser = TestUser.ADMIN,
        includes: Array<String> = emptyArray(),
    ): HttpResponse =
        get("$URL/$id") {
            authenticateAs(user)
            if (includes.isNotEmpty()) include(*includes)
        }

    private companion object {
        const val URL = "/api/train-sets"
    }
}
