package cz.feicargo.typecargo.api.rest

import cz.feicargo.cargotype.api.rest.dto.CargoTypeDTO
import cz.feicargo.cargotype.api.rest.dto.response.CargoTypeResponseDTO
import cz.feicargo.util.E2ETest
import cz.feicargo.util.TestUser
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals

class GetCargoTypesE2ETest : E2ETest() {
    @Test
    fun `return all cargo types to customer`() =
        e2eTest { client ->
            val response = client.get(URL) { authenticateAs(TestUser.CUSTOMER) }

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(
                listOf(
                    CargoTypeDTO(1, "WOOD"),
                    CargoTypeDTO(2, "COAL"),
                    CargoTypeDTO(3, "IRON_ORE"),
                    CargoTypeDTO(4, "BULK_MATERIALS"),
                    CargoTypeDTO(5, "LIQUID_CHEMICALS"),
                ),
                // Endpoint pořadí položek nezaručuje
                response.body<CargoTypeResponseDTO>().items.sortedBy(CargoTypeDTO::id),
            )
        }

    @Test
    fun `return all cargo types to admin`() =
        e2eTest { client ->
            val response = client.get(URL) { authenticateAs(TestUser.ADMIN) }

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(5, response.body<CargoTypeResponseDTO>().items.size)
        }

    @Test
    fun `reject request without token`() =
        e2eTest { client ->
            val response = client.get(URL)

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    private companion object {
        const val URL = "/api/cargo-types/all"
    }
}
