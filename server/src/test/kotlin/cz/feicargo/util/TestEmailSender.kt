package cz.feicargo.util

import cz.feicargo.notification.sender.EmailMessage
import cz.feicargo.notification.sender.EmailSender
import io.ktor.server.application.Application
import io.ktor.server.plugins.di.dependencies
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds

/** Místo odeslání přes SMTP e-maily jen zaznamená. */
object TestEmailSender : EmailSender {
    private var emails = Channel<EmailMessage>(Channel.UNLIMITED)

    override fun send(message: EmailMessage) {
        emails.trySend(message)
    }

    /** Vrátí další odeslaný e-mail; odesílá se na pozadí, proto se na něj čeká. */
    suspend fun awaitEmail(): EmailMessage = withTimeout(5.seconds) { emails.receive() }

    fun reset() {
        emails = Channel(Channel.UNLIMITED)
    }
}

/**
 * Musí se načíst před `dependencyInjectionModule`: v testech Ktor DI při opakované registraci
 * ponechá tu první.
 */
fun Application.testDoublesModule() {
    dependencies {
        provide<EmailSender> { TestEmailSender }
    }
}
