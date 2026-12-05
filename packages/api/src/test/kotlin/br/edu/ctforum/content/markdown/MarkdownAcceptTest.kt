package br.edu.ctforum.content.markdown

import br.edu.ctforum.content.internal.MarkdownImpl
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Plan markdown S2, criteria 7-9: what a body may not have, and what only looks like it. */
class MarkdownAcceptTest {
    private val markdown = MarkdownImpl()

    private fun assertRefused(
        code: String,
        vararg bodies: String,
    ) = bodies.forEach { assertEquals(code, assertFailsWith<ApiException>(it) { markdown.accept(it) }.code, it) }

    private fun assertKept(vararg bodies: String) = bodies.forEach { assertEquals(it, markdown.accept(it)) }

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

    private fun assertCleaned(vararg cases: Pair<String, String>) =
        cases.forEach { (sent, stored) -> assertEquals(stored, markdown.accept(sent), sent) }

    @Test
    fun `criterion 12 - a Markdown image is refused, whatever its address`() {
        assertRefused(
            "image_not_allowed",
            "![a](https://x/y.png)",
            "![a][r]\n\n[r]: https://x/y.png",
            "![a](y.png)",
            "![](javascript:y())",
            "> - **![a](/y.png)**",
            "[![a](https://x/y.png)](https://x)",
        )
        assertKept("`![a](https://x/y.png)`", "```\n![a](y.png)\n```", "![a][sem definição]")
    }

    @Test
    fun `HTML and an image in the same body answer html_not_allowed`() {
        assertRefused("html_not_allowed", "![a](y.png) <b>", "<b> ![a](y.png)")
    }

    @Test
    fun `criterion 13 - the address of another scheme is removed and the text kept`() {
        assertCleaned(
            "[clique](javascript:y())" to "clique",
            "[a][r]\n\n[r]: data:text/html,x" to "a",
            "[a][]\n\n[a]: data:x" to "a",
            "[a]\n\n[a]: data:x" to "a",
            "<javascript:y()>" to "javascript:y()",
            "[f](ftp://x/y)" to "f",
            "[t](tel:123)" to "t",
            "[a](JaVaScRiPt:y())" to "a",
            "[a](javascript&#58;y())" to "a",
            "[a](java&#9;script:y)" to "a",
            "[a](<  javascript:y>)" to "a",
            "[a](&#1;javascript:y)" to "a",
            "[a](vbscript:y \"título\")" to "a",
            "[r]: javascript:y" to "",
            "[r]: https://ok\n[r]: javascript:y\n\n[r]" to "[r]: https://ok\n\n[r]",
            "[](javascript:y())" to "",
        )
    }

    @Test
    fun `criterion 14 - http, https, mailto and relative addresses are kept`() {
        assertKept(
            "[a](HTTPS://x)",
            "[a](http://x)",
            "[a](mailto:a@b.com)",
            "[a](/caminho)",
            "[a](#ancora)",
            "[a](pagina.html)",
            "[a](//host/x)",
            "[a](?q=a:b)",
            "[a](dir/a:b)",
            "[foto](https://x/y.png)",
            "\\![a](https://x/y.png)",
            "[a][r]\n\n[r]: /x 'javascript:y'",
            "<Mailto:a@b.com>",
        )
    }

    @Test
    fun `criterion 15 - a link in code is stored as sent`() {
        assertKept(
            "`[a](javascript:y)`",
            "```\n[a](javascript:y)\n[r]: javascript:y\n```",
            "    <javascript:y>",
            "~~~\n<ftp://x>\n~~~",
        )
    }

    @Test
    fun `criterion 16 - only the address leaves, wherever the link is`() {
        assertCleaned(
            "# T\n\n**[a](x:1)**  e   `c`\n- [b](x:2) fim" to "# T\n\n**a**  e   `c`\n- b fim",
            "    [a](x:1)\n\n[a](x:1)" to "    [a](x:1)\n\na",
            "> [um\n> dois](javascript:y\n> \"t\") fim" to "> um\n> dois fim",
            "[um\n](x:1) [\ndois](x:2)" to "um\n \ndois",
            "um\r\n[dois\r\ntrês](x:1)\r\nquatro" to "um\r\ndois\r\ntrês\r\nquatro",
            "😀 [é **x**](x:1) 😀" to "😀 é **x** 😀",
            "&amp; \\* https://a.com/b [c](x:1)" to "&amp; \\* https://a.com/b c",
            "[a [b] c](x:1)" to "a [b] c",
            "[a `]` c](x:1)" to "a `]` c",
            "-\t[a](x:1)\n\n\t[b](x:2)" to "-\ta\n\n\tb",
            "| a \\| b | [l \\| m](x:1) |\n|---|---|\n| \\| [k](x:2) \\| | `\\|` <xx:3> |" to
                "| a \\| b | l \\| m |\n|---|---|\n| \\| k \\| | `\\|` xx:3 |",
            "> | a |\n> |---|\n> | \\|\\| [k](x:2) |" to "> | a |\n> |---|\n> | \\|\\| k |",
            "antes\n\n[r]: x:1\n\ndepois [r]" to "antes\n\n\ndepois r",
            "[r]: x:1\r\n[s]: https://ok\r\n[r] [s]" to "[s]: https://ok\r\nr [s]",
            "> [r]: x:1\n> [r]" to "> \n> r",
            "[r]:\n  x:1\n  'título'\n\ntexto" to "texto",
            "ftp:y e [a](x:1)" to "ftp:y e a",
            "| \\\\| [a](x:1) |\n|---|" to "| \\\\| a |\n|---|",
            // a scheme has at least two characters, so this is only text
            "<x:3> [a](x:1)" to "<x:3> a",
        )
    }

    @Test
    fun `criterion 17 - what a removal forms is cleaned or refused`() {
        assertCleaned(
            "[[a](x:1)](javascript:y)" to "a",
            "[[[a](x:1)](x:2)](x:3)" to "a",
            "[<xx:y>](javascript:y)" to "xx:y",
            "[a](x:1)\n\n    b" to "a\n\n    b",
            "[r]: x:1\n\n    @ana" to "    @ana",
        )
        assertRefused("image_not_allowed", "[!](x:1)[a](https://y)")
        assertRefused("html_not_allowed", "<[b](x:1)>")
        assertRefused("validation_failed", "[".repeat(40) + "a" + "](x:1)".repeat(40))
    }

    @Test
    fun `a body whose tables ask for too many cells is refused, and a stored one is still read`() {
        // under the comment limit of 5000 characters, a million cells once the short rows are padded
        val huge = "|".repeat(816) + "\n" + "-|".repeat(815) + "\n" + "x\n".repeat(1226) + "x"
        assertRefused("validation_failed", huge)
        assertEquals(true, markdown.plainText("$huge @ana").endsWith("x x @ana"))
        assertEquals(true, markdown.mentionableText("$huge @ana").contains("@ana"))

        val large = "|a".repeat(100) + "|\n" + "|-".repeat(100) + "|\n" + "|b|\n".repeat(150)
        assertKept(large)
        // the limit is for the body, not for each table
        assertRefused("validation_failed", "$large\n$large")
    }

    @Test
    fun `criterion 26 - a bare address of another scheme is refused, written as such or left by a removal`() {
        assertRefused(
            "link_not_allowed",
            "javascript://x%0Aalert(1)",
            "veja ftp://x/y",
            "data://text/html,x",
            "**VBScript://x**",
            "| a |\n|---|\n| ftp://x |",
            "<javascript://x%0Aalert(1)>",
            "<ftp://x/y>",
            "[ftp://x](javascript:y)",
            "jdbc:postgresql://localhost/forum",
        )
        assertKept(
            "`ftp://x`",
            "```\njdbc:postgresql://localhost/forum\n```",
            "[ftp://x](https://x.com)",
            "https://x.com http://y.com www.z.com a@b.com",
            "ftp:y javascript:z()",
        )
        assertRefused("html_not_allowed", "ftp://x <b>")
        assertRefused("image_not_allowed", "ftp://x ![a](y.png)")
    }
}
