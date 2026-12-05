package br.edu.ctforum.content.markdown

import br.edu.ctforum.content.MarkdownSource
import br.edu.ctforum.content.internal.MarkdownImpl
import br.edu.ctforum.shared.ApiException
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.CustomNode
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.LinkReferenceDefinition
import org.commonmark.node.Node
import org.commonmark.parser.Parser
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan markdown criteria 16 and 17 over random bodies, read back with the plain commonmark parser of the same dialect. */
class MarkdownFuzzTest {
    private val markdown = MarkdownImpl()

    private val plain =
        Parser
            .builder()
            .extensions(listOf(TablesExtension.create(), StrikethroughExtension.create(), AutolinkExtension.create()))
            .build()

    private val pieces =
        listOf(
            "[",
            "[",
            "]",
            "]",
            "(",
            ")",
            "(x:1)",
            "](",
            "[r]: ",
            "[r]",
            "x:y",
            "javascript:z",
            "https://x",
            "<x:y>",
            "<xx:y>",
            "<",
            ">",
            "!",
            "`",
            "```",
            "~~~",
            "\n",
            "\n",
            "\n\n",
            "\r\n",
            " ",
            " ",
            "    ",
            "\t",
            "- ",
            "> ",
            "1. ",
            "|",
            "|",
            "\\|",
            "\\",
            "\n|---|\n",
            "|-|-|",
            "a",
            "b ",
            "*",
            "_",
            "~~",
            "\\@",
            "@",
            "# ",
            "===",
            "---",
            "\"t\"",
            "'",
            "é",
            "😀",
            "&amp;",
            "&#58;",
            "www.a.com",
            "a@b.com",
            "ftp://x",
            "//",
            "<ftp://x>",
        )

    private fun forbidden(body: String): List<String> {
        val found = mutableListOf<String>()

        fun check(address: String) {
            val scheme = Regex("^([A-Za-z][A-Za-z0-9+.-]*):").find(address)?.groupValues?.get(1)
            if (scheme != null && scheme.lowercase() !in setOf("http", "https", "mailto")) found += address
        }
        plain.parse(body).accept(
            object : AbstractVisitor() {
                override fun visit(link: Link) {
                    check(link.destination)
                    visitChildren(link)
                }

                override fun visit(definition: LinkReferenceDefinition) = check(definition.destination)

                override fun visit(image: Image) {
                    found += "image"
                }

                override fun visit(html: HtmlInline) {
                    found += "html"
                }

                override fun visit(html: HtmlBlock) {
                    found += "html"
                }

                override fun visit(node: CustomNode) = visitChildren(node as Node)
            },
        )
        return found
    }

    private fun isSubsequence(
        part: String,
        whole: String,
    ): Boolean {
        var at = 0
        return part.all { c ->
            at = whole.indexOf(c, at) + 1
            at > 0
        }
    }

    @Test
    fun `what is accepted has nothing forbidden, only lost characters and reads the same again`() {
        val random = Random(20261204)
        val unreadable = mutableListOf<String>()
        var cleaned = 0
        repeat(200_000) {
            val sent = MarkdownSource(buildString { repeat(random.nextInt(1, 30)) { append(pieces.random(random)) } }).trimmed
            val stored =
                try {
                    markdown.accept(sent)
                } catch (e: ApiException) {
                    if (e.code == "validation_failed") unreadable += sent
                    return@repeat
                }
            if (stored != sent) cleaned++
            assertEquals(emptyList(), forbidden(stored), "sent ${sent.escaped()} stored ${stored.escaped()}")
            assertTrue(isSubsequence(stored, sent), "sent ${sent.escaped()} stored ${stored.escaped()}")
            assertEquals(stored, markdown.accept(stored), sent.escaped())
            markdown.mentionableText(stored)
        }
        assertEquals(emptyList(), unreadable.sortedBy { it.length }.take(5).map { it.escaped() }, "${unreadable.size} refused")
        assertTrue(cleaned > 1000, "only $cleaned bodies were cleaned")
    }

    private fun String.escaped() = "\"" + replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\""
}
