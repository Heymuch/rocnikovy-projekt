package cz.feicargo.notification.template

import cz.feicargo.notification.sender.EmailMessage
import cz.feicargo.order.entity.Order
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import java.math.BigDecimal
import java.time.Instant

object OrderEmailTemplates {

    fun orderCreated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    ): EmailMessage {
        val label = EmailFormatting.orderLabel(order)
        return email(user, "Objednávka $label byla přijata do systému") {
            paragraph(
                "vaše přepravní objednávka $label byla úspěšně zaregistrována do systému FEICargo " +
                    "a zařazena do fronty k automatickému přiřazení k vlakové soupravě.",
            )
            list(
                title = "Přehled zadané objednávky:",
                "Trasa: $stationFromName → $stationToName (${EmailFormatting.distance(routeLengthKm)})",
                "Preferovaný odjezd: ${EmailFormatting.dateTime(order.preferredDeparture)}",
                "Preferovaný příjezd: ${EmailFormatting.dateTime(order.preferredArrival)}",
                order.cargo?.let { "Počet vagónů: ${it.wagonCount}" },
                "Odhadovaná cena přepravy: ${EmailFormatting.price(order.totalPrice)}",
            )
            paragraph(
                "Jakmile systém objednávku přiřadí ke konkrétní vlakové soupravě, zašleme vám potvrzovací " +
                    "e-mail s přesnými termíny nakládky a vykládky a konečnou cenou.",
            )
        }
    }

    fun orderUpdated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    ): EmailMessage {
        val label = EmailFormatting.orderLabel(order)
        return email(user, "Objednávka $label byla upravena") {
            paragraph(
                "úpravy vaší přepravní objednávky $label byly úspěšně uloženy. Objednávka zůstává " +
                    "zařazena ve frontě pro přiřazení k vlakové soupravě.",
            )
            list(
                title = "Aktuální přehled objednávky:",
                "Trasa: $stationFromName → $stationToName (${EmailFormatting.distance(routeLengthKm)})",
                "Preferovaný odjezd: ${EmailFormatting.dateTime(order.preferredDeparture)}",
                "Preferovaný příjezd: ${EmailFormatting.dateTime(order.preferredArrival)}",
                order.cargo?.let { "Počet vagónů: ${it.wagonCount}" },
                "Aktuální odhadovaná cena přepravy: ${EmailFormatting.price(order.totalPrice)}",
            )
        }
    }

    fun orderCancelled(
        user: User,
        order: Order,
        stationFromName: String?,
        stationToName: String?,
    ): EmailMessage {
        val label = EmailFormatting.orderLabel(order)
        return email(user, "Objednávka $label byla zrušena") {
            paragraph(
                "potvrzujeme, že vaše přepravní objednávka $label byla zrušena a odebrána z fronty " +
                    "před přiřazením ke vlakové soupravě.",
            )
            if (stationFromName != null && stationToName != null) {
                paragraph("Zrušená trasa: $stationFromName → $stationToName")
            }
            paragraph(
                "Za zrušenou objednávku vám nejsou účtovány žádné poplatky. V případě potřeby můžete " +
                    "kdykoliv vytvořit novou objednávku v klientské sekci systému FEICargo.",
            )
        }
    }

    fun orderConfirmed(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
        finalTotalPrice: BigDecimal,
        loadDate: Instant,
        unloadDate: Instant,
    ): EmailMessage {
        val label = EmailFormatting.orderLabel(order)
        return email(user, "Objednávka $label byla potvrzena a zařazena do vlaku ${trainSet.code}") {
            paragraph(
                "vaše přepravní objednávka $label byla úspěšně potvrzena a přiřazena k vlakové soupravě " +
                    "${trainSet.code}.",
            )
            list(
                title = "Přehled přepravy:",
                "Trasa: $stationFromName → $stationToName",
                "Termín nakládky: ${EmailFormatting.dateTime(loadDate)}",
                "Plánovaný odjezd vlaku: ${EmailFormatting.dateTime(trainSet.departureDate)}",
                "Plánovaný příjezd vlaku: ${EmailFormatting.dateTime(trainSet.arrivalDate)}",
                "Termín vykládky: ${EmailFormatting.dateTime(unloadDate)}",
                "Konečná cena přepravy: ${EmailFormatting.price(finalTotalPrice)}",
            )
            paragraph("Stav své objednávky můžete kdykoliv sledovat v klientské sekci systému FEICargo.")
        }
    }

    fun orderInTransit(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    ): EmailMessage {
        val label = EmailFormatting.orderLabel(order)
        return email(user, "Objednávka $label je na cestě (vlak ${trainSet.code})") {
            paragraph(
                "vlaková souprava ${trainSet.code} s vaší zásilkou $label právě vyjela ze stanice $stationFromName.",
            )
            list(
                title = null,
                "Cílová stanice: $stationToName",
                "Předpokládaný příjezd: ${EmailFormatting.dateTime(trainSet.arrivalDate)}",
            )
        }
    }

    fun orderDelivered(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationToName: String,
    ): EmailMessage {
        val label = EmailFormatting.orderLabel(order)
        return email(user, "Objednávka $label dorazila do cílové stanice $stationToName") {
            paragraph(
                "vaše zásilka $label přepravovaná vlakem ${trainSet.code} dorazila do cílové stanice " +
                    "$stationToName a je připravena k vykládce.",
            )
            order.unloadDate?.let {
                list(title = null, "Termín dokončení vykládky: ${EmailFormatting.dateTime(it)}")
            }
            paragraph("Děkujeme, že využíváte služeb FEICargo.")
        }
    }

    fun orderExpired(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        reason: OrderExpirationReason,
    ): EmailMessage {
        val label = EmailFormatting.orderLabel(order)
        return email(user, "Objednávku $label nebylo možné zařadit do vlaku") {
            paragraph(
                "vaši přepravní objednávku $label se bohužel nepodařilo přiřadit k žádné vlakové soupravě " +
                    "a byla uzavřena.",
            )
            paragraph(
                when (reason) {
                    OrderExpirationReason.ARRIVAL_NO_LONGER_ACHIEVABLE ->
                        "Důvod: do preferovaného termínu příjezdu " +
                            "(${EmailFormatting.dateTime(order.preferredArrival)}) již přepravu nelze stihnout."
                    OrderExpirationReason.EXCEEDS_LOCOMOTIVE_CAPACITY ->
                        "Důvod: celková hmotnost zásilky včetně vagónů přesahuje kapacitu " +
                            "nejsilnější dostupné lokomotivy."
                },
            )
            list(
                title = "Přehled objednávky:",
                "Trasa: $stationFromName → $stationToName",
                "Preferovaný odjezd: ${EmailFormatting.dateTime(order.preferredDeparture)}",
                "Preferovaný příjezd: ${EmailFormatting.dateTime(order.preferredArrival)}",
            )
            paragraph(
                when (reason) {
                    OrderExpirationReason.ARRIVAL_NO_LONGER_ACHIEVABLE ->
                        "Za objednávku vám nejsou účtovány žádné poplatky. Pokud přeprava stále platí, " +
                            "vytvořte prosím novou objednávku s pozdějším termínem příjezdu."
                    OrderExpirationReason.EXCEEDS_LOCOMOTIVE_CAPACITY ->
                        "Za objednávku vám nejsou účtovány žádné poplatky. Zásilku prosím rozdělte " +
                            "do více menších objednávek."
                },
            )
        }
    }

    private fun email(
        user: User,
        subject: String,
        content: EmailBodyBuilder.() -> Unit,
    ): EmailMessage =
        EmailMessage(
            toEmail = user.email.value,
            toName = user.name.value,
            subject = subject,
            body = EmailBodyBuilder(user.name.value).apply(content).build(),
        )
}
