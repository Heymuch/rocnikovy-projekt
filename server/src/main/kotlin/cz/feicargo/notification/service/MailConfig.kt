package cz.feicargo.notification.service

data class MailConfig(
    val host: String,
    val port: Int,
    val from: String,
    val fromName: String,
    val username: String = "",
    val password: String = "",
    val startTls: Boolean = false,
    val timeoutMillis: Long = 10_000,
)
