package cz.feicargo.notification.template

/**
 * Sestaví text e-mailu z odstavců a odrážkových seznamů včetně oslovení a podpisu.
 * Bloky se oddělují prázdným řádkem, takže text nezávisí na odsazení ve zdrojovém kódu.
 */
class EmailBodyBuilder(
    private val recipientName: String,
) {
    private val blocks = mutableListOf<String>()

    fun paragraph(text: String) {
        blocks += text
    }

    /** Odrážkový seznam; položky `null` se vynechají. */
    fun list(
        title: String?,
        vararg items: String?,
    ) {
        val lines = items.filterNotNull().map { "- $it" }
        if (lines.isEmpty()) return
        blocks += (listOfNotNull(title) + lines).joinToString("\n")
    }

    fun build(): String = (listOf("Dobrý den, $recipientName,") + blocks + SIGNATURE).joinToString("\n\n")

    private companion object {
        const val SIGNATURE = "S pozdravem,\nTým FEICargo"
    }
}
