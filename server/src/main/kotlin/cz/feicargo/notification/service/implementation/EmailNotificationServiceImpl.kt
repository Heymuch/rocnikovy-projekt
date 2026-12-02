package cz.feicargo.notification.service.implementation

import cz.feicargo.notification.service.EmailNotificationService
import cz.feicargo.notification.service.MailConfig
import cz.feicargo.order.entity.Order
import cz.feicargo.trainset.entity.TrainSet
import cz.feicargo.user.entity.User
import jakarta.mail.Authenticator
import jakarta.mail.Message
import jakarta.mail.PasswordAuthentication
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Properties

class EmailNotificationServiceImpl(
    private val config: MailConfig,
) : EmailNotificationService {

    private val logger = LoggerFactory.getLogger(EmailNotificationServiceImpl::class.java)
    private val pragueZone = ZoneId.of("Europe/Prague")
    private val dateFormatter = DateTimeFormatter.ofPattern("d. M. yyyy 'v' HH:mm")
    private val czechLocale = Locale.forLanguageTag("cs-CZ")

    private fun formatDateTime(instant: Instant): String =
        dateFormatter.format(instant.atZone(pragueZone))

    private fun formatOrderLabel(order: Order): String =
        if (order.name.isNotBlank()) "„${order.name}“ (${order.code})" else order.code

    private fun formatPrice(amount: BigDecimal): String {
        val formatter = NumberFormat.getNumberInstance(czechLocale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return "${formatter.format(amount)} Kč"
    }

    private fun formatDistance(km: Double): String {
        val formatter = NumberFormat.getNumberInstance(czechLocale).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 1
        }
        return "${formatter.format(km)} km"
    }

    override suspend fun sendOrderCreated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    ) {
        val orderLabel = formatOrderLabel(order)
        val subject = "Objednávka $orderLabel byla přijata do systému"
        val wagonLine = order.cargo?.let { "\n            - Počet vagónů: ${it.wagonCount}" }.orEmpty()
        val body = """
            Dobrý den, ${user.name.value},

            vaše přepravní objednávka $orderLabel byla úspěšně zaregistrována do systému FEICargo a zařazena do fronty k automatickému přiřazení k vlakové soupravě.

            Přehled zadané objednávky:
            - Trasa: $stationFromName → $stationToName (${formatDistance(routeLengthKm)})
            - Preferovaný odjezd: ${formatDateTime(order.preferredDeparture)}
            - Preferovaný příjezd: ${formatDateTime(order.preferredArrival)}$wagonLine
            - Odhadovaná cena přepravy: ${formatPrice(order.totalPrice)}

            Jakmile systém objednávku přiřadí ke konkrétní vlakové soupravě, zašleme vám potvrzovací e-mail s přesnými termíny nakládky a vykládky a konečnou cenou.

            S pozdravem,
            Tým FEICargo
        """.trimIndent()

        sendEmail(user.email.value, user.name.value, subject, body)
    }

    override suspend fun sendOrderUpdated(
        user: User,
        order: Order,
        stationFromName: String,
        stationToName: String,
        routeLengthKm: Double,
    ) {
        val orderLabel = formatOrderLabel(order)
        val subject = "Objednávka $orderLabel byla upravena"
        val wagonLine = order.cargo?.let { "\n            - Počet vagónů: ${it.wagonCount}" }.orEmpty()
        val body = """
            Dobrý den, ${user.name.value},

            úpravy vaší přepravní objednávky $orderLabel byly úspěšně uloženy. Objednávka zůstává zařazena ve frontě pro přiřazení k vlakové soupravě.

            Aktuální přehled objednávky:
            - Trasa: $stationFromName → $stationToName (${formatDistance(routeLengthKm)})
            - Preferovaný odjezd: ${formatDateTime(order.preferredDeparture)}
            - Preferovaný příjezd: ${formatDateTime(order.preferredArrival)}$wagonLine
            - Aktuální odhadovaná cena přepravy: ${formatPrice(order.totalPrice)}

            S pozdravem,
            Tým FEICargo
        """.trimIndent()

        sendEmail(user.email.value, user.name.value, subject, body)
    }

    override suspend fun sendOrderDeleted(
        user: User,
        order: Order,
        stationFromName: String?,
        stationToName: String?,
    ) {
        val orderLabel = formatOrderLabel(order)
        val subject = "Objednávka $orderLabel byla zrušena"
        val routeSection = if (stationFromName != null && stationToName != null) {
            "\n\n            Zrušená trasa: $stationFromName → $stationToName"
        } else {
            ""
        }
        val body = """
            Dobrý den, ${user.name.value},

            potvrzujeme, že vaše přepravní objednávka $orderLabel byla zrušena a odebrána z fronty před přiřazením ke vlakové soupravě.$routeSection

            Za zrušenou objednávku vám nejsou účtovány žádné poplatky. V případě potřeby můžete kdykoliv vytvořit novou objednávku v klientské sekci systému FEICargo.

            S pozdravem,
            Tým FEICargo
        """.trimIndent()

        sendEmail(user.email.value, user.name.value, subject, body)
    }

    override suspend fun sendOrderConfirmed(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
        finalTotalPrice: BigDecimal,
        loadDate: Instant,
        unloadDate: Instant,
    ) {
        val orderLabel = formatOrderLabel(order)
        val subject = "Objednávka $orderLabel byla potvrzena a zařazena do vlaku ${trainSet.code}"
        val body = """
            Dobrý den, ${user.name.value},

            vaše přepravní objednávka $orderLabel byla úspěšně potvrzena a přiřazena k vlakové soupravě ${trainSet.code}.

            Přehled přepravy:
            - Trasa: $stationFromName → $stationToName
            - Termín nakládky: ${formatDateTime(loadDate)}
            - Plánovaný odjezd vlaku: ${formatDateTime(trainSet.departureDate)}
            - Plánovaný příjezd vlaku: ${formatDateTime(trainSet.arrivalDate)}
            - Termín vykládky: ${formatDateTime(unloadDate)}
            - Konečná cena přepravy: ${formatPrice(finalTotalPrice)}

            Stav své objednávky můžete kdykoliv sledovat v klientské sekci systému FEICargo.

            S pozdravem,
            Tým FEICargo
        """.trimIndent()

        sendEmail(user.email.value, user.name.value, subject, body)
    }

    override suspend fun sendOrderInTransit(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    ) {
        val orderLabel = formatOrderLabel(order)
        val subject = "Objednávka $orderLabel je na cestě (vlak ${trainSet.code})"
        val body = """
            Dobrý den, ${user.name.value},

            vlaková souprava ${trainSet.code} s vaší zásilkou $orderLabel právě vyjela ze stanice $stationFromName.

            - Cílová stanice: $stationToName
            - Předpokládaný příjezd: ${formatDateTime(trainSet.arrivalDate)}

            S pozdravem,
            Tým FEICargo
        """.trimIndent()

        sendEmail(user.email.value, user.name.value, subject, body)
    }

    override suspend fun sendOrderDelivered(
        user: User,
        order: Order,
        trainSet: TrainSet,
        stationFromName: String,
        stationToName: String,
    ) {
        val orderLabel = formatOrderLabel(order)
        val subject = "Objednávka $orderLabel dorazila do cílové stanice $stationToName"
        val unloadSection = order.unloadDate?.let {
            "\n\n            - Termín dokončení vykládky: ${formatDateTime(it)}"
        }.orEmpty()
        val body = """
            Dobrý den, ${user.name.value},

            vaše zásilka $orderLabel přepravovaná vlakem ${trainSet.code} dorazila do cílové stanice $stationToName a je připravena k vykládce.$unloadSection

            Děkujeme, že využíváte služeb FEICargo.

            S pozdravem,
            Tým FEICargo
        """.trimIndent()

        sendEmail(user.email.value, user.name.value, subject, body)
    }

    private suspend fun sendEmail(
        toEmail: String,
        toName: String,
        subject: String,
        body: String,
    ) {
        withContext(Dispatchers.IO) {
            try {
                val props = Properties().apply {
                    put("mail.smtp.host", config.host)
                    put("mail.smtp.port", config.port.toString())
                    put("mail.smtp.auth", config.username.isNotBlank().toString())
                    put("mail.smtp.starttls.enable", config.startTls.toString())
                }

                val session = if (config.username.isNotBlank()) {
                    Session.getInstance(
                        props,
                        object : Authenticator() {
                            override fun getPasswordAuthentication(): PasswordAuthentication =
                                PasswordAuthentication(config.username, config.password)
                        },
                    )
                } else {
                    Session.getInstance(props)
                }

                val message = MimeMessage(session).apply {
                    setFrom(InternetAddress(config.from, config.fromName, "UTF-8"))
                    setRecipient(Message.RecipientType.TO, InternetAddress(toEmail, toName, "UTF-8"))
                    setSubject(subject, "UTF-8")
                    setText(body, "UTF-8")
                }

                Transport.send(message)
                logger.info("Notification email '{}' sent to {}", subject, toEmail)
            } catch (e: Exception) {
                logger.error("Failed to send notification email '{}' to {}", subject, toEmail, e)
            }
        }
    }
}
