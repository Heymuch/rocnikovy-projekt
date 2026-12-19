package cz.feicargo.commons.usecase

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

class IncludeTest {
    @Test
    fun `find include by key`() {
        Include.entries.forEach { assertEquals(it, Include.fromKey(it.key)) }
        assertEquals(Include.RAILWAY_NODE, Include.fromKey("railwayNode"))
    }

    @Test
    fun `find no include by unknown key`() {
        listOf("", "unknown", "RAILWAY_NODE", "railwaynode").forEach { assertNull(Include.fromKey(it), it) }
    }

    @Test
    fun `load data only when they are requested`() =
        runBlocking<Unit> {
            val includes = setOf(Include.STATION)

            assertEquals(listOf("Praha"), includes.loadIf(Include.STATION) { listOf("Praha") })
            assertNull(includes.loadIf<String>(Include.WAGON) { fail("Data must not be loaded.") })
        }
}
