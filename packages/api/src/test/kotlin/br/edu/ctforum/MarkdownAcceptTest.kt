package br.edu.ctforum

import br.edu.ctforum.content.Markdown
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Plan markdown S2, criteria 7-9: what a body may not have, and what only looks like it. */
class MarkdownAcceptTest {
    private fun assertRefused(
        code: String,
        vararg bodies: String,
    ) = bodies.forEach { assertEquals(code, assertFailsWith<ApiException>(it) { Markdown.accept(it) }.code, it) }

    private fun assertKept(vararg bodies: String) = bodies.forEach { assertEquals(it, Markdown.accept(it)) }

    @Test
    fun `criterion 7 - HTML outside code is refused`() {
        assertRefused(
            "html_not_allowed",
            "<script>x()</script>",
            "<b>a</b>",
            "<img src=x onerror=y()>",
            "<a href=\"https://x\">t</a>",
            "<br/>",
            "</div>",
            "<!-- nota -->",
            "<!DOCTYPE html>",
            "List<String>",
            "> - **<i>**",
            "| a |\n|---|\n| <br> |",
            "| a \\| b |\n|---|\n| \\| <br> |",
            "[<b>](https://x)",
            "texto\n\n<div>\noi\n</div>",
        )
    }

    @Test
    fun `criterion 8 - HTML inside code is stored as sent`() {
        assertKept(
            "`List<String>`",
            "```\n<script>x()</script>\n```",
            "~~~html\n<div>\n~~~",
            "    <b>a</b>",
            "> ```\n> <br/>\n> ```",
            "| a |\n|---|\n| `<br>` |",
        )
    }

    @Test
    fun `criterion 9 - a less than sign that forms no HTML is accepted`() {
        assertKept("a < b", "x<3", "\\<div>", "<https://x.com>", "<ana@x.com>", "->  <- <> < /div>")
    }
}
