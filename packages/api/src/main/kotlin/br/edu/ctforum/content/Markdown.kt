package br.edu.ctforum.content

import br.edu.ctforum.shared.ApiException
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.Block
import org.commonmark.node.Code
import org.commonmark.node.CustomNode
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.Text
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser
import org.commonmark.parser.PostProcessor
import org.commonmark.parser.beta.InlineContentParser
import org.commonmark.parser.beta.InlineContentParserFactory
import org.commonmark.parser.beta.ParsedInline
import org.springframework.http.HttpStatus

/**
 * How the body of a post or a comment is read (AD-039): CommonMark with the GFM extensions tables, strikethrough and
 * automatic links. Pure (AD-014). Trees are walked without recursion, because a body can nest thousands of levels.
 */
object Markdown {
    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*):")
    private val ALLOWED_SCHEMES = setOf("http", "https", "mailto")

    private val parser: Parser =
        Parser
            .builder()
            // Registered before the extensions, so it only sees the links that were written as such.
            .postProcessor(MarkWrittenLinks)
            .extensions(listOf(TablesExtension.create(), StrikethroughExtension.create(), AutolinkExtension.create()))
            .customInlineContentParserFactory(EscapedAtFactory)
            .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
            .build()

    /** Only the blank lines at the start and the space at the end: the indentation of the first line means code. */
    fun trim(body: String): String {
        val end = body.trimEnd()
        val first = end.indexOfFirst { !it.isWhitespace() }
        if (first < 0) return ""
        return end.substring(end.lastIndexOfAny(charArrayOf('\n', '\r'), first) + 1)
    }

    /**
     * The body as it may be stored. HTML outside code is 400 `html_not_allowed` (AD-039). An edit calls this after its
     * own checks, so authorship, state and window are answered first.
     */
    fun accept(body: String): String {
        var html = false
        walk(parser.parse(body)) {
            html = html || it is HtmlInline || it is HtmlBlock
            true
        }
        if (html) throw refused("html_not_allowed", "HTML is not allowed in a body; put code between backticks.")
        return body
    }

    private fun refused(
        code: String,
        detail: String,
    ) = ApiException(HttpStatus.BAD_REQUEST, code, detail)

    /**
     * The displayed text of a body where a mention can be written: code, automatic links, the address of a link, HTML,
     * images and an escaped `\@` are left out, each replaced by a space where it would join two pieces of text.
     */
    fun mentionableText(body: String): String {
        val text = StringBuilder()
        walk(parser.parse(body), leave = { if (it is Block || it is TableCell) text.append('\n') }) { node ->
            when (node) {
                is Text -> text.append(node.literal)
                is SoftLineBreak, is HardLineBreak -> text.append('\n')
                is Code, is EscapedAt -> text.append(' ')
                is FencedCodeBlock, is IndentedCodeBlock -> Unit
                is Link -> if (isAutomatic(node, body)) return@walk text.append(' ').let { false }
                is Image, is HtmlInline, is HtmlBlock -> return@walk false
            }
            true
        }
        return text.toString()
    }

    /** `<address>`, or an address the autolink extension found in the text; one with another scheme is only text. */
    private fun isAutomatic(
        link: Link,
        source: String,
    ): Boolean =
        if (link.parent is WrittenLink) {
            source[rangeOf(link, source).first] == '<'
        } else {
            isAllowed(link.destination)
        }

    /** As a browser reads the scheme: tabs and line breaks ignored, leading space and control characters dropped. */
    private fun isAllowed(destination: String): Boolean {
        val address = destination.filterNot { it == '\t' || it == '\n' || it == '\r' }.trimStart { it <= ' ' }
        val scheme = SCHEME.find(address)?.groupValues?.get(1) ?: return true
        return scheme.lowercase() in ALLOWED_SCHEMES
    }

    /** Where a written node is in the source, end exclusive. */
    private fun rangeOf(
        node: Node,
        source: String,
    ): IntRange {
        val first = node.sourceSpans.first()
        val last = node.sourceSpans.last()
        val cell = generateSequence(node.parent) { it.parent }.firstOrNull { it is TableCell }
        val start = first.inputIndex
        val end = last.inputIndex + last.length
        return if (cell == null) start until end else inCell(cell, start, source) until inCell(cell, end, source)
    }

    /**
     * commonmark 0.33 reads a table cell after turning each `\|` into `|`, and reports positions in that shorter text:
     * this gives back the position in the source.
     */
    private fun inCell(
        cell: Node,
        reported: Int,
        source: String,
    ): Int {
        var real = cell.sourceSpans.first().inputIndex
        while (source[real] == ' ' || source[real] == '\t') real++
        var counted = real
        while (counted < reported) {
            if (source[real] == '\\' && real + 1 < source.length) {
                counted += if (source[real + 1] == '|') 1 else 2
                real += 2
            } else {
                counted++
                real++
            }
        }
        return real
    }

    /** Depth first, in document order; [enter] answers whether to go into the children, [leave] follows them. */
    private fun walk(
        root: Node,
        leave: (Node) -> Unit = {},
        enter: (Node) -> Boolean,
    ) {
        var node = root
        var descend = enter(node)
        while (true) {
            val child = node.firstChild.takeIf { descend }
            if (child != null) {
                node = child
            } else {
                leave(node)
                while (node !== root && node.next == null) {
                    node = node.parent
                    leave(node)
                }
                if (node === root) return
                node = node.next
            }
            descend = enter(node)
        }
    }

    /** `\@`: shown as an at sign, but never a mention. */
    private class EscapedAt : CustomNode()

    /** Wraps a link of the CommonMark syntax, `[text](address)` or `<address>`. */
    private class WrittenLink : CustomNode()

    private object EscapedAtFactory : InlineContentParserFactory {
        override fun getTriggerCharacters(): Set<Char> = setOf('\\')

        override fun create() =
            InlineContentParser { state ->
                val scanner = state.scanner()
                scanner.next()
                if (scanner.next('@')) ParsedInline.of(EscapedAt(), scanner.position()) else ParsedInline.none()
            }
    }

    private object MarkWrittenLinks : PostProcessor {
        override fun process(node: Node): Node {
            val links = mutableListOf<Link>()
            walk(node) {
                if (it is Link) links += it
                true
            }
            links.forEach {
                val mark = WrittenLink()
                it.insertBefore(mark)
                mark.appendChild(it)
            }
            return node
        }
    }
}
