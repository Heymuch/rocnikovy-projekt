package cz.feicargo.notification.template

import kotlin.test.Test
import kotlin.test.assertEquals

class EmailBodyBuilderTest {
    @Test
    fun `separate blocks by empty line and add greeting and signature`() {
        val body =
            EmailBodyBuilder("Harry Potter")
                .apply {
                    paragraph("první odstavec")
                    list(title = "Přehled:", "jedna", "dvě")
                    paragraph("druhý odstavec")
                }.build()

        assertEquals(
            """
            Dobrý den, Harry Potter,

            první odstavec

            Přehled:
            - jedna
            - dvě

            druhý odstavec

            S pozdravem,
            Tým FEICargo
            """.trimIndent(),
            body,
        )
    }

    @Test
    fun `omit missing items and title of list`() {
        assertEquals("- jedna\n- dvě", bodyOf { list(title = null, "jedna", null, "dvě") })
    }

    @Test
    fun `omit list without items`() {
        assertEquals(
            bodyOf { paragraph("text") },
            bodyOf {
                list(title = "Přehled:", null)
                paragraph("text")
            },
        )
    }

    /** Text bez oslovení a podpisu. */
    private fun bodyOf(content: EmailBodyBuilder.() -> Unit): String =
        EmailBodyBuilder("Harry")
            .apply(content)
            .build()
            .removePrefix("Dobrý den, Harry,\n\n")
            .removeSuffix("\n\nS pozdravem,\nTým FEICargo")
}
