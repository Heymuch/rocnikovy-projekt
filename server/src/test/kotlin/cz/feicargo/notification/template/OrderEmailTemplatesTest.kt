package cz.feicargo.notification.template

import cz.feicargo.notification.sender.EmailMessage
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.util.SampleUser
import cz.feicargo.util.sampleOrder
import cz.feicargo.util.sampleTrainSet
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class OrderEmailTemplatesTest {
    private val user = SampleUser.HARRY
    private val order =
        sampleOrder(
            name = "Uhlí",
            preferredDeparture = Instant.parse("2026-01-10T07:00:00Z"),
            preferredArrival = Instant.parse("2026-01-14T07:00:00Z"),
        ).copy(code = "ORD-1")
    private val trainSet =
        sampleTrainSet(
            departureDate = Instant.parse("2026-01-13T09:00:00Z"),
            arrivalDate = Instant.parse("2026-01-13T15:00:00Z"),
        )

    @Test
    fun `describe created order`() {
        val email = OrderEmailTemplates.orderCreated(user, order, "Praha", "Ostrava", 350.0)

        assertEquals("Objednávka „Uhlí“ (ORD-1) byla přijata do systému", email.subject)
        assertAddressedToUser(email)
        assertContains(
            email.body,
            """
            Přehled zadané objednávky:
            - Trasa: Praha → Ostrava (350 km)
            - Preferovaný odjezd: 10. 1. 2026 v 08:00
            - Preferovaný příjezd: 14. 1. 2026 v 08:00
            - Počet vagónů: 6
            - Odhadovaná cena přepravy: 98${NBSP}094,00 Kč
            """.trimIndent(),
        )
    }

    @Test
    fun `describe updated order`() {
        val email = OrderEmailTemplates.orderUpdated(user, order, "Praha", "Ostrava", 350.0)

        assertEquals("Objednávka „Uhlí“ (ORD-1) byla upravena", email.subject)
        assertAddressedToUser(email)
        assertContains(
            email.body,
            """
            Aktuální přehled objednávky:
            - Trasa: Praha → Ostrava (350 km)
            - Preferovaný odjezd: 10. 1. 2026 v 08:00
            - Preferovaný příjezd: 14. 1. 2026 v 08:00
            - Počet vagónů: 6
            - Aktuální odhadovaná cena přepravy: 98${NBSP}094,00 Kč
            """.trimIndent(),
        )
    }

    @Test
    fun `omit wagon count of order without cargo`() {
        val email = OrderEmailTemplates.orderCreated(user, order.copy(cargo = null), "Praha", "Ostrava", 350.0)

        assertFalse("Počet vagónů" in email.body)
    }

    @Test
    fun `describe cancelled order`() {
        val email = OrderEmailTemplates.orderCancelled(user, order, "Praha", "Ostrava")

        assertEquals("Objednávka „Uhlí“ (ORD-1) byla zrušena", email.subject)
        assertAddressedToUser(email)
        assertContains(email.body, "Zrušená trasa: Praha → Ostrava")
    }

    @Test
    fun `omit unknown route of cancelled order`() {
        listOf(null to null, "Praha" to null, null to "Ostrava").forEach { (from, to) ->
            assertFalse("Zrušená trasa" in OrderEmailTemplates.orderCancelled(user, order, from, to).body)
        }
    }

    @Test
    fun `describe confirmed order with final price and dates`() {
        val email =
            OrderEmailTemplates.orderConfirmed(
                user = user,
                order = order,
                trainSet = trainSet,
                stationFromName = "Praha",
                stationToName = "Ostrava",
                finalTotalPrice = BigDecimal("62760.67"),
                loadDate = Instant.parse("2026-01-13T03:00:00Z"),
                unloadDate = Instant.parse("2026-01-13T21:00:00Z"),
            )

        assertEquals("Objednávka „Uhlí“ (ORD-1) byla potvrzena a zařazena do vlaku TRAIN-2026-ABC123", email.subject)
        assertAddressedToUser(email)
        assertContains(
            email.body,
            """
            Přehled přepravy:
            - Trasa: Praha → Ostrava
            - Termín nakládky: 13. 1. 2026 v 04:00
            - Plánovaný odjezd vlaku: 13. 1. 2026 v 10:00
            - Plánovaný příjezd vlaku: 13. 1. 2026 v 16:00
            - Termín vykládky: 13. 1. 2026 v 22:00
            - Konečná cena přepravy: 62${NBSP}760,67 Kč
            """.trimIndent(),
        )
    }

    @Test
    fun `describe order in transit`() {
        val email = OrderEmailTemplates.orderInTransit(user, order, trainSet, "Praha", "Ostrava")

        assertEquals("Objednávka „Uhlí“ (ORD-1) je na cestě (vlak TRAIN-2026-ABC123)", email.subject)
        assertAddressedToUser(email)
        assertContains(email.body, "právě vyjela ze stanice Praha.")
        assertContains(email.body, "- Cílová stanice: Ostrava\n- Předpokládaný příjezd: 13. 1. 2026 v 16:00")
    }

    @Test
    fun `describe delivered order`() {
        val unloadDate = Instant.parse("2026-01-13T21:00:00Z")
        val email = OrderEmailTemplates.orderDelivered(user, order.copy(unloadDate = unloadDate), trainSet, "Ostrava")

        assertEquals("Objednávka „Uhlí“ (ORD-1) dorazila do cílové stanice Ostrava", email.subject)
        assertAddressedToUser(email)
        assertContains(email.body, "- Termín dokončení vykládky: 13. 1. 2026 v 22:00")
    }

    @Test
    fun `omit unknown unload date of delivered order`() {
        val email = OrderEmailTemplates.orderDelivered(user, order.copy(unloadDate = null), trainSet, "Ostrava")

        assertFalse("vykládky:" in email.body)
    }

    @Test
    fun `explain why order expired and what to do`() {
        val late = expiredEmail(OrderExpirationReason.ARRIVAL_NO_LONGER_ACHIEVABLE)
        assertContains(late.body, "do preferovaného termínu příjezdu (14. 1. 2026 v 08:00) již přepravu nelze stihnout")
        assertContains(late.body, "novou objednávku s pozdějším termínem příjezdu")

        val heavy = expiredEmail(OrderExpirationReason.EXCEEDS_LOCOMOTIVE_CAPACITY)
        assertContains(heavy.body, "přesahuje kapacitu nejsilnější dostupné lokomotivy")
        assertContains(heavy.body, "rozdělte do více menších objednávek")

        listOf(late, heavy).forEach { email ->
            assertEquals("Objednávku „Uhlí“ (ORD-1) nebylo možné zařadit do vlaku", email.subject)
            assertAddressedToUser(email)
            assertContains(email.body, "- Trasa: Praha → Ostrava")
        }
    }

    private fun expiredEmail(reason: OrderExpirationReason) = OrderEmailTemplates.orderExpired(user, order, "Praha", "Ostrava", reason)

    private fun assertAddressedToUser(email: EmailMessage) {
        assertEquals(user.email.value, email.toEmail)
        assertEquals(user.name.value, email.toName)
        assertContains(email.body, "Dobrý den, ${user.name.value},")
    }

    private companion object {
        /** Čeština odděluje tisíce nezlomitelnou mezerou. */
        const val NBSP = "\u00A0"
    }
}
