package cz.feicargo.notification.sender

import cz.feicargo.notification.service.MailConfig
import jakarta.mail.Authenticator
import jakarta.mail.Message
import jakarta.mail.PasswordAuthentication
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import java.util.Properties

class SmtpEmailSender(
    private val config: MailConfig,
) : EmailSender {
    private val session: Session = createSession()

    override fun send(message: EmailMessage) {
        val mimeMessage =
            MimeMessage(session).apply {
                setFrom(InternetAddress(config.from, config.fromName, CHARSET))
                setRecipient(Message.RecipientType.TO, InternetAddress(message.toEmail, message.toName, CHARSET))
                setSubject(message.subject, CHARSET)
                setText(message.body, CHARSET)
            }
        Transport.send(mimeMessage)
    }

    private fun createSession(): Session {
        val hasCredentials = config.username.isNotBlank()

        val props =
            Properties().apply {
                put("mail.smtp.host", config.host)
                put("mail.smtp.port", config.port.toString())
                put("mail.smtp.auth", hasCredentials.toString())
                put("mail.smtp.starttls.enable", config.startTls.toString())
                put("mail.smtp.connectiontimeout", config.timeoutMillis.toString())
                put("mail.smtp.timeout", config.timeoutMillis.toString())
                put("mail.smtp.writetimeout", config.timeoutMillis.toString())
            }

        if (!hasCredentials) return Session.getInstance(props)

        return Session.getInstance(
            props,
            object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication = PasswordAuthentication(config.username, config.password)
            },
        )
    }

    private companion object {
        const val CHARSET = "UTF-8"
    }
}
