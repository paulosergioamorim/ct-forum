package br.edu.ctforum.content.markdown

import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.Markdown
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** Plan markdown S4, criteria 19-21: the body as it reads. */
class MarkdownPlainTextTest {
    private fun assertReads(vararg cases: Pair<String, String>) =
        cases.forEach { (body, text) -> assertEquals(text, Markdown.plainText(body), body) }

    @Test
    fun `criterion 19 - no Markdown and no link address, blocks separated by one space`() {
        assertReads(
            "**oi** [aqui](https://x)" to "oi aqui",
            "> citado" to "citado",
            "a\n\nb" to "a b",
            "a\nb\\\nc" to "a b c",
            "# Título\n\n- um\n- *dois*\n\n---\n\n1. ~~três~~" to "Título um dois três",
            "| a | b |\n|---|---|\n| c \\| d | e |" to "a b c | d e",
            "[a][r]\n\n[r]: https://x.com/segredo 'oculto'" to "a",
            "veja https://x.com/p e <https://y.com> a@b.com" to "veja https://x.com/p e https://y.com a@b.com",
            "\\@ana \\* &amp;" to "@ana * &",
            "antes <b>x</b> ![alt](y.png) depois\n\n<div>\nbloco\n</div>" to "antes x depois",
            "pa**lav**ra" to "palavra",
            "" to "",
        )
    }

    @Test
    fun `criterion 20 - the content of code stays`() {
        assertReads(
            "use `List<String>`" to "use List<String>",
            "```kotlin\nval a = 1\nval b = \"**x**\"\n```\nfim" to "val a = 1 val b = \"**x**\" fim",
            "    [a](https://x)" to "[a](https://x)",
        )
    }

    @Test
    fun `criterion 21 - the cut keeps at most 200 characters and no half character`() {
        assertEquals("a".repeat(200), ContentTargetDto.cut("a".repeat(201)))
        assertEquals("a".repeat(199), ContentTargetDto.cut("a".repeat(199) + "😀"))
        assertEquals("a".repeat(198) + "😀", ContentTargetDto.cut("a".repeat(198) + "😀b"))
    }
}
