package cz.feicargo.notification.template

import cz.feicargo.util.sampleOrder
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class EmailFormattingTest {
    @Test
    fun `format time in Prague time zone`() {
        assertEquals("10. 1. 2026 v 08:05", EmailFormatting.dateTime(Instant.parse("2026-01-10T07:05:00Z")))
        // Letní čas, v Praze už je další den
        assertEquals("2. 7. 2026 v 00:30", EmailFormatting.dateTime(Instant.parse("2026-07-01T22:30:00Z")))
    }

    @Test
    fun `format price in Czech format with two decimal places`() {
        assertEquals("98${NBSP}094,00 Kč", EmailFormatting.price(BigDecimal("98094")))
        assertEquals("1${NBSP}234${NBSP}567,50 Kč", EmailFormatting.price(BigDecimal("1234567.5")))
        assertEquals("0,05 Kč", EmailFormatting.price(BigDecimal("0.05")))
    }

    @Test
    fun `format distance with at most one decimal place`() {
        assertEquals("350 km", EmailFormatting.distance(350.0))
        assertEquals("12,3 km", EmailFormatting.distance(12.34))
        assertEquals("1${NBSP}000,5 km", EmailFormatting.distance(1000.5))
    }

    @Test
    fun `label order by name and code`() {
        val order = sampleOrder().copy(code = "ORD-1")

        assertEquals("„Uhlí“ (ORD-1)", EmailFormatting.orderLabel(order.copy(name = "Uhlí")))
        assertEquals("ORD-1", EmailFormatting.orderLabel(order.copy(name = " ")))
    }

    private companion object {
        /** Čeština odděluje tisíce nezlomitelnou mezerou. */
        const val NBSP = "\u00A0"
    }
}
