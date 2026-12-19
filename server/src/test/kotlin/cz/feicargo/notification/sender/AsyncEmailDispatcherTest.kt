package cz.feicargo.notification.sender

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class AsyncEmailDispatcherTest {
    @Test
    fun `deliver queued messages in order before closing`() {
        val sender = FlakyEmailSender()

        dispatcher(sender).use { dispatcher -> listOf("1", "2", "3").forEach { dispatcher.enqueue(message(it)) } }

        assertEquals(listOf("1", "2", "3"), sender.delivered)
    }

    @Test
    fun `repeat failed delivery`() {
        val sender = FlakyEmailSender(failuresBySubject = mapOf("1" to 2))

        dispatcher(sender).use { it.enqueue(message("1")) }

        assertEquals(listOf("1", "1", "1"), sender.attempts)
        assertEquals(listOf("1"), sender.delivered)
    }

    @Test
    fun `give up after last attempt and continue with next message`() {
        val sender = FlakyEmailSender(failuresBySubject = mapOf("1" to Int.MAX_VALUE))

        dispatcher(sender).use { dispatcher -> listOf("1", "2").forEach { dispatcher.enqueue(message(it)) } }

        assertEquals(listOf("1", "1", "1", "2"), sender.attempts)
        assertEquals(listOf("2"), sender.delivered)
    }

    @Test
    fun `drop message enqueued after closing`() {
        val sender = FlakyEmailSender()
        val dispatcher = dispatcher(sender)

        dispatcher.close()
        dispatcher.enqueue(message("1"))

        assertTrue(sender.attempts.isEmpty())
    }

    @Test
    fun `do not wait for retry longer than shutdown timeout`() {
        val sender = FlakyEmailSender(failuresBySubject = mapOf("1" to Int.MAX_VALUE))
        val dispatcher = dispatcher(sender, retryDelay = 1.hours, shutdownTimeout = 50.milliseconds)
        dispatcher.enqueue(message("1"))
        assertTrue(sender.firstAttempt.await(5, TimeUnit.SECONDS))

        assertTrue(measureTime { dispatcher.close() } < 5.seconds)
        assertEquals(listOf("1"), sender.attempts)
    }

    private fun dispatcher(
        sender: EmailSender,
        retryDelay: Duration = 1.milliseconds,
        shutdownTimeout: Duration = 5.seconds,
    ) = AsyncEmailDispatcher(sender, maxAttempts = 3, retryDelay = retryDelay, shutdownTimeout = shutdownTimeout)

    private fun message(subject: String) = EmailMessage("harry.potter@example.com", "Harry Potter", subject, "text")

    /** U každé zprávy nejdřív selže tolikrát, kolik určuje [failuresBySubject]. */
    private class FlakyEmailSender(
        private val failuresBySubject: Map<String, Int> = emptyMap(),
    ) : EmailSender {
        val attempts = CopyOnWriteArrayList<String>()
        val delivered = CopyOnWriteArrayList<String>()
        val firstAttempt = CountDownLatch(1)

        override fun send(message: EmailMessage) {
            attempts += message.subject
            firstAttempt.countDown()
            if (attempts.count { it == message.subject } <= (failuresBySubject[message.subject] ?: 0)) {
                throw IllegalStateException("SMTP server is not available.")
            }
            delivered += message.subject
        }
    }
}
