package cz.feicargo.notification.sender

data class EmailMessage(
    val toEmail: String,
    val toName: String,
    val subject: String,
    val body: String,
)
