package cz.feicargo.notification.service.implementation

import cz.feicargo.notification.sender.AsyncEmailDispatcher
import cz.feicargo.notification.sender.EmailMessage
import cz.feicargo.notification.sender.EmailSender
import cz.feicargo.notification.template.OrderEmailTemplates
import cz.feicargo.order.entity.OrderExpirationReason
import cz.feicargo.util.SampleUser
import cz.feicargo.util.daysFromNow
import cz.feicargo.util.sampleOrder
import cz.feicargo.util.sampleTrainSet
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

class EmailNotificationServiceImplTest {
    @Test
    fun `send email from matching template for every event`() {
        val user = SampleUser.HARRY
        val order = sampleOrder()
        val trainSet = sampleTrainSet()
        val price = BigDecimal("62760.67")
        val loadDate = daysFromNow(9)
        val unloadDate = daysFromNow(11)
        val reason = OrderExpirationReason.EXCEEDS_LOCOMOTIVE_CAPACITY
        val sender = RecordingEmailSender()

        // Zavření dispatcheru počká na odeslání celé fronty
        AsyncEmailDispatcher(sender).use { dispatcher ->
            with(EmailNotificationServiceImpl(dispatcher)) {
                sendOrderCreated(user, order, FROM, TO, 350.0)
                sendOrderUpdated(user, order, FROM, TO, 350.0)
                sendOrderCancelled(user, order, FROM, TO)
                sendOrderConfirmed(user, order, trainSet, FROM, TO, price, loadDate, unloadDate)
                sendOrderInTransit(user, order, trainSet, FROM, TO)
                sendOrderDelivered(user, order, trainSet, FROM, TO)
                sendOrderExpired(user, order, FROM, TO, reason)
            }
        }

        assertEquals(
            listOf(
                OrderEmailTemplates.orderCreated(user, order, FROM, TO, 350.0),
                OrderEmailTemplates.orderUpdated(user, order, FROM, TO, 350.0),
                OrderEmailTemplates.orderCancelled(user, order, FROM, TO),
                OrderEmailTemplates.orderConfirmed(user, order, trainSet, FROM, TO, price, loadDate, unloadDate),
                OrderEmailTemplates.orderInTransit(user, order, trainSet, FROM, TO),
                OrderEmailTemplates.orderDelivered(user, order, trainSet, TO),
                OrderEmailTemplates.orderExpired(user, order, FROM, TO, reason),
            ),
            sender.messages,
        )
    }

    private class RecordingEmailSender : EmailSender {
        val messages = CopyOnWriteArrayList<EmailMessage>()

        override fun send(message: EmailMessage) {
            messages += message
        }
    }

    private companion object {
        const val FROM = "Praha"
        const val TO = "Ostrava"
    }
}
