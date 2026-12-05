package br.edu.ctforum.content.markdown

import br.edu.ctforum.content.MarkdownSource
import br.edu.ctforum.content.internal.ContentPolicyImpl
import br.edu.ctforum.content.internal.MarkdownImpl
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals

/** Plan markdown S1, criteria 1-6: where a mention counts in a Markdown body. */
class MarkdownMentionTest {
    private val markdown = MarkdownImpl()
    private val policy = ContentPolicyImpl(markdown)

    private fun nicknames(body: String) = policy.mentionedNicknames(body)

    private fun assertNobody(vararg bodies: String) = bodies.forEach { assertEquals(emptyList(), nicknames(it), it) }

    private fun assertAna(vararg bodies: String) = bodies.forEach { assertEquals(listOf("ana"), nicknames(it), it) }

    @Test
    fun `criterion 1 - code mentions nobody`() {
        assertNobody(
            "`@ana`",
            "use `` @ana ` `` aqui",
            "```\n@ana\n```",
            "```kotlin @ana\nx\n```",
            "~~~\n@ana\n~~~",
            "    @ana",
            "texto\n\n    @ana\n",
            "> ```\n> @ana\n> ```",
            "- item\n\n  ```\n  @ana\n  ```",
            "| a |\n|---|\n| `@ana` |",
            "```\n@ana sem fechar",
        )
    }

    @Test
    fun `criterion 2 - displayed text mentions`() {
        assertAna(
            "oi @ana",
            "**@ana**",
            "*oi* @ana",
            "- @ana",
            "1. @ana",
            "| a |\n|---|\n| @ana |",
            "| @ana |\n|---|",
            "> @ana",
            "~~@ana~~",
            "[@ana](https://x.com)",
            "[fale com @ana][r]\n\n[r]: https://x.com",
            "[https://x.com/@ana](https://x.com)",
            "# @ana",
            "linha\n@ana",
            "linha\\\n@ana",
            "`código`@ana",
            "https://x.com @ana",
            "&#64;ana",
            "\\\\@ana",
            "\\@@ana",
        )
        assertEquals(listOf("ana", "bia"), nicknames("| @ana | @bia |\n|---|---|"))
    }

    @Test
    fun `criterion 3 - what is not displayed text mentions nobody`() {
        assertNobody(
            "\\@ana",
            "oi \\@ana!",
            "[perfil](https://x.com/@ana)",
            "[perfil](/@ana \"@ana\")",
            "[r]: https://x.com/@ana",
            "veja [r]\n\n[r]: /@ana",
            "https://site.com/@ana",
            "veja www.site.com/@ana",
            "<https://site.com/@ana>",
            "&amp; \\* https://site.com/@ana",
            "| a \\| b |\n|---|\n| \\| <https://site.com/@ana> |",
            "a@ana.com",
            "<a@ana.com>",
            "![@ana](https://x.com/a.png)",
            "<div>\n@ana\n</div>",
            "<b title=\"@ana\">x</b>",
        )
    }

    @Test
    fun `criterion 4 - an edit adds what the displayed text did not have`() {
        fun added(
            before: String,
            after: String,
        ) = policy.addedNicknames(nicknames(before), nicknames(after))

        assertEquals(listOf("ana"), added("`@ana`", "@ana"))
        assertEquals(emptyList(), added("@ana", "**@ana**"))
    }

    @Test
    fun `criterion 5 - boundary, case and the cap hold over the displayed text`() {
        assertAna("(@ANA)", "@ana, @Ana")
        assertNobody("x@ana", "**x**@ana", "9@ana", "x_@ana")
        val owners = (1..12).associate { "u$it" to UUID.randomUUID() }
        val body = "`@u12` " + (1..11).joinToString("\n- ") { "@u$it" }

        val mentioned = policy.mentionedUsers(nicknames(body), owners, UUID.randomUUID(), owners.getValue("u11"))

        assertEquals((1..11).map { owners.getValue("u$it") }, mentioned.toList())
    }

    @Test
    fun `criterion 6 - only the blank lines at the start and the space at the end are removed`() {
        assertEquals("    @ana", MarkdownSource("\n    @ana\n\n").trimmed)
        assertEquals("    @ana", MarkdownSource(" \t\r\n\r\n    @ana  ").trimmed)
        assertEquals("  oi\n\n    x", MarkdownSource("  oi\n\n    x \n").trimmed)
        assertEquals("", MarkdownSource("  \n \r\n\t ").trimmed)
        assertEquals("", MarkdownSource("").trimmed)
    }

    @Test
    fun `a body nested thousands of levels deep is read`() {
        assertAna(">".repeat(9000) + " @ana", "- ".repeat(4000) + "@ana")
    }
}
