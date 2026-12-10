package cz.feicargo.notification.sender

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Odesílá e-maily na pozadí, aby požadavek uživatele nečekal na SMTP server.
 * Zprávy se řadí do fronty a jeden worker je postupně odesílá; při chybě se odeslání
 * opakuje ([maxAttempts] pokusů s rostoucím odstupem).
 *
 * Fronta je jen v paměti – e-maily čekající ve frontě se při pádu serveru ztratí.
 * Plně spolehlivé doručení by vyžadovalo tabulku `outbox` v databázi.
 */
class AsyncEmailDispatcher(
    private val sender: EmailSender,
    private val maxAttempts: Int = 3,
    private val retryDelay: Duration = 30.seconds,
    private val shutdownTimeout: Duration = 10.seconds,
) : AutoCloseable {
    private val logger = LoggerFactory.getLogger(AsyncEmailDispatcher::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("email-dispatcher"))
    private val queue = Channel<EmailMessage>(Channel.UNLIMITED)

    private val worker =
        scope.launch {
            for (message in queue) {
                deliver(message)
            }
        }

    fun enqueue(message: EmailMessage) {
        val result = queue.trySend(message)
        if (result.isFailure) {
            logger.error("Email queue is closed, notification '{}' to {} was dropped", message.subject, message.toEmail)
        }
    }

    private suspend fun deliver(message: EmailMessage) {
        for (attempt in 1..maxAttempts) {
            try {
                sender.send(message)
                logger.info("Notification email '{}' sent to {}", message.subject, message.toEmail)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (attempt == maxAttempts) {
                    logger.error(
                        "Failed to send notification email '{}' to {} after {} attempts",
                        message.subject,
                        message.toEmail,
                        maxAttempts,
                        e,
                    )
                    return
                }
                logger.warn(
                    "Sending notification email '{}' to {} failed (attempt {}/{}), retrying: {}",
                    message.subject,
                    message.toEmail,
                    attempt,
                    maxAttempts,
                    e.message,
                )
                delay(retryDelay * attempt)
            }
        }
    }

    /** Při vypínání serveru nechá worker dokončit frontu (nejdéle [shutdownTimeout]). */
    override fun close() {
        queue.close()
        runBlocking {
            withTimeoutOrNull(shutdownTimeout) { worker.join() }
        }
        scope.cancel()
    }
}
