package cz.feicargo.notification.sender

/** Odeslání e-mailu přes konkrétní transport (SMTP). Volání je blokující. */
interface EmailSender {
    /** @throws Exception pokud se e-mail nepodaří odeslat */
    fun send(message: EmailMessage)
}
