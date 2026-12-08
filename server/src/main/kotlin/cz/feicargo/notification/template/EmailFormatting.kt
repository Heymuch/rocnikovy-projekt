package cz.feicargo.notification.template

import cz.feicargo.order.entity.Order
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formátování hodnot v e-mailech (čeština, pražský čas). */
object EmailFormatting {
    private val pragueZone = ZoneId.of("Europe/Prague")
    private val dateFormatter = DateTimeFormatter.ofPattern("d. M. yyyy 'v' HH:mm")
    private val czechLocale = Locale.forLanguageTag("cs-CZ")

    fun dateTime(instant: Instant): String =
        dateFormatter.format(instant.atZone(pragueZone))

    fun orderLabel(order: Order): String =
        if (order.name.isNotBlank()) "„${order.name}“ (${order.code})" else order.code

    fun price(amount: BigDecimal): String =
        "${numberFormat(minFractionDigits = 2, maxFractionDigits = 2).format(amount)} Kč"

    fun distance(km: Double): String =
        "${numberFormat(minFractionDigits = 0, maxFractionDigits = 1).format(km)} km"

    private fun numberFormat(minFractionDigits: Int, maxFractionDigits: Int): NumberFormat =
        NumberFormat.getNumberInstance(czechLocale).apply {
            minimumFractionDigits = minFractionDigits
            maximumFractionDigits = maxFractionDigits
        }
}
