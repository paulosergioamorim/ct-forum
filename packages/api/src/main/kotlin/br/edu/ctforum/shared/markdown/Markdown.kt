package br.edu.ctforum.shared.markdown

import br.edu.ctforum.shared.error.ApiException
import org.commonmark.Extension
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
import org.commonmark.node.LinkReferenceDefinition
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
import org.springframework.stereotype.Component
import java.util.BitSet

/** What the API says about a `body` it receives (AD-039). */
const val BODY_FORMAT =
    "Markdown: CommonMark with the GFM tables, strikethrough and automatic links. Outside code, HTML, images and bare addresses " +
        "of a scheme other than http, https or mailto are refused, and the address of a link with such a scheme is removed, " +
        "so the stored body can differ from this one."

/** The most characters of a preview (see [Markdown.preview]). */
const val MARKDOWN_PREVIEW_LENGTH = 200

/**
 * How the body of a post or a comment is read (AD-039): CommonMark with the GFM extensions tables, strikethrough and
 * automatic links. Pure (AD-014). Trees are walked without recursion, because a body can nest thousands of levels.
 */
@Component
class Markdown {
    /**
     * The body as it may be stored: the address of a link or of a reference definition with another scheme than `http`,
     * `https` or `mailto` is removed, its text kept and the rest of the body untouched (AD-039). Refused with 400: HTML
     * outside code (`html_not_allowed`), otherwise a Markdown image (`image_not_allowed`), such an address written bare
     * (`link_not_allowed`, AD-042), and tables with too many cells or a link that cannot be removed
     * (`validation_failed`). An edit calls this after its own checks, so authorship, state and window are answered first.
     *
     * A removal can form new Markdown, so the result is read again until nothing changes; a body that needs more than
     * [MAX_PASSES] is refused, because each pass reads the whole body and only a body built for it needs them.
     */
    fun accept(body: String): String {
        var current = body
        repeat(MAX_PASSES) {
            val cleaned = removeAddresses(current)
            if (cleaned == current) return current
            current = MarkdownSource(cleaned).trimmed
        }
        throw unreadable()
    }

    /** One reading of [source]: refuses what may not be there and takes out the addresses it finds. */
    private fun removeAddresses(source: String): String {
        val found = scan(source)
        refuseWhatIsNotAllowed(found)
        return withoutCut(source, found.cut)
    }

    /** What one reading of a body found: what is refused, and the positions of the addresses to take out. */
    private class Findings(
        val cells: Int,
        val hasHtml: Boolean,
        val hasImage: Boolean,
        val hasBareAddress: Boolean,
        val cut: BitSet,
    )

    private fun scan(source: String): Findings {
        var cells = 0
        var hasHtml = false
        var hasImage = false
        var hasBareAddress = false
        val cut = BitSet(source.length)
        val document = standard.parseWithTables(source) ?: throw tooManyCells()
        walk(document) { node ->
            when (node) {
                is TableCell -> {
                    cells++
                }

                is HtmlInline, is HtmlBlock -> {
                    hasHtml = true
                }

                is Image -> {
                    hasImage = true
                }

                is Link -> {
                    if (!isAllowed(node.destination)) {
                        if (node.parent is WrittenLink) cutLink(node, source, cut) else hasBareAddress = true
                    }
                }

                is LinkReferenceDefinition -> {
                    if (!isAllowed(node.destination)) cutDefinition(node, source, cut)
                }
            }
            true
        }
        return Findings(cells, hasHtml, hasImage, hasBareAddress, cut)
    }

    /** When a body has more than one problem, the first of these is the one answered. */
    private fun refuseWhatIsNotAllowed(found: Findings) {
        // The parser's limit is for each table; this one is for the whole body, which every preview reads again.
        if (found.cells > MAX_TABLE_CELLS) throw tooManyCells()
        if (found.hasHtml) throw refused("html_not_allowed", "HTML is not allowed in a body; put code between backticks.")
        if (found.hasImage) throw refused("image_not_allowed", "Images are not allowed in a body.")
        if (found.hasBareAddress) {
            throw refused("link_not_allowed", "Only http, https and mailto addresses can be written as text; put others between backticks.")
        }
    }

    private fun withoutCut(
        source: String,
        cut: BitSet,
    ): String {
        if (cut.isEmpty) return source
        return buildString { source.forEachIndexed { i, c -> if (!cut[i]) append(c) } }
    }

    /** `<address>` loses the brackets and stays as text; `[text](address)` and `[text][label]` keep only the text. */
    private fun cutLink(
        link: Link,
        source: String,
        cut: BitSet,
    ) {
        val range = rangeOf(link, source)
        if (source[range.first] == '<' && source[range.last] == '>') {
            cut.set(range.first)
            cut.set(range.last)
            return
        }
        // A line break at the end of the text has no position, so the closing bracket is looked for after the rest.
        val lastPlaced = generateSequence(link.lastChild) { it.previous }.firstOrNull { it.sourceSpans.isNotEmpty() }
        val close = source.indexOf(']', lastPlaced?.let { rangeOf(it, source).last + 1 } ?: (range.first + 1))
        if (source[range.first] != '[' || source[range.last] !in ")]" || close !in range) throw unreadable()
        cut.set(range.first)
        cut.set(close, range.last + 1)
    }

    /** A definition goes whole, with its line when nothing else is on it. */
    private fun cutDefinition(
        definition: Node,
        source: String,
        cut: BitSet,
    ) {
        val range = rangeOf(definition, source)
        if (!source.substring(range.first, range.last + 1).trimStart().startsWith('[')) throw unreadable()
        val lineStart = source.lastIndexOfAny(LINE_ENDS, range.first) + 1
        var lineEnd = source.indexOfAny(LINE_ENDS, range.last + 1).takeIf { it >= 0 } ?: source.length
        val alone = source.substring(lineStart, range.first).isBlank() && source.substring(range.last + 1, lineEnd).isBlank()
        if (!alone) {
            cut.set(range.first, range.last + 1)
            return
        }
        if (source.startsWith("\r\n", lineEnd)) {
            lineEnd += 2
        } else if (lineEnd < source.length) {
            lineEnd++
        }
        cut.set(lineStart, lineEnd)
    }

    private fun tooManyCells() = ApiException.validation("The tables in the body have too many cells.")

    private fun unreadable() = ApiException.validation("A link in the body could not be removed; rewrite it.")

    private fun refused(
        code: String,
        detail: String,
    ) = ApiException(HttpStatus.BAD_REQUEST, code, detail)

    /**
     * The body as it reads: the displayed text, code included, without Markdown, link addresses, images or HTML, the
     * blocks and lines separated by one space. What previews show (the search reads the body as written, AD-076). Never
     * fails on a stored body.
     */
    fun plainText(body: String): String {
        val displayed = displayedText(standard.read(body), replacement = ::codeLiteral)
        return displayed.split(WHITESPACE).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /**
     * The start of a text already read (see [plainText]): at most [MARKDOWN_PREVIEW_LENGTH] characters, without
     * leaving half of a character that takes two (an emoji). It does not read Markdown.
     */
    fun preview(text: String): String =
        text.take(MARKDOWN_PREVIEW_LENGTH).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }

    /**
     * The displayed text of a body where an `@nickname` may mention someone: code, automatic links, the address of a link, HTML,
     * images and an escaped `\@` are left out, each replaced by a space where it would join two pieces of text. Never fails
     * on a stored body.
     */
    fun mentionableText(body: String): String =
        displayedText(forMentions.read(body)) { node ->
            if (isHiddenFromMentions(node, body)) " " else null
        }

    /**
     * The text a tree displays. [replacement] may answer, for a node, the text to show in its place (its children are
     * then skipped); `null` leaves the node to the general rule: text is shown, a line break is a line break, and
     * images and HTML show nothing.
     */
    private fun displayedText(
        root: Node,
        replacement: (Node) -> String?,
    ): String {
        val text = StringBuilder()
        walk(root, leave = { if (it is Block || it is TableCell) text.append('\n') }) { node ->
            val replaced = replacement(node)
            when {
                replaced != null -> text.append(replaced)
                node is Text -> text.append(node.literal)
                node is SoftLineBreak || node is HardLineBreak -> text.append('\n')
            }
            replaced == null && !isSkipped(node)
        }
        return text.toString()
    }

    private fun isSkipped(node: Node): Boolean = node is Image || node is HtmlInline || node is HtmlBlock

    private fun codeLiteral(node: Node): String? =
        when (node) {
            is Code -> node.literal
            is FencedCodeBlock -> node.literal
            is IndentedCodeBlock -> node.literal
            else -> null
        }

    /** What a mention cannot be written in: code, an escaped `\@` and an address nobody wrote as a link text. */
    private fun isHiddenFromMentions(
        node: Node,
        body: String,
    ): Boolean = codeLiteral(node) != null || node is EscapedAt || (node is Link && isAutomatic(node, body))

    /** `<address>`, or an address the autolink extension found in the text. */
    private fun isAutomatic(
        link: Link,
        source: String,
    ): Boolean = link.parent !is WrittenLink || source[rangeOf(link, source).first] == '<'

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
        repeat(reported - real) {
            real += if (source[real] == '\\' && source.getOrNull(real + 1) == '|') 2 else 1
        }
        return real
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

    private companion object {
        val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*):")
        val ALLOWED_SCHEMES = setOf("http", "https", "mailto")
        val WHITESPACE = Regex("\\s+")
        val LINE_ENDS = charArrayOf('\n', '\r')
        const val MAX_PASSES = 10
        const val MAX_TABLE_CELLS = 20_000

        val standard = Dialect(mentions = false)

        /** The same dialect, with `\@` kept apart from `@`. Only for mentions: the extra node changes where addresses are found. */
        val forMentions = Dialect(mentions = true)

        class Dialect(
            mentions: Boolean,
        ) {
            private val withTables = parser(mentions, TablesExtension.builder().maxCells(MAX_TABLE_CELLS).build())

            /** For a stored body whose tables are over the limit: its pipes are then read as plain text. */
            private val withoutTables = parser(mentions)

            /** The tree of a body, or null when its tables ask for more than [MAX_TABLE_CELLS] cells. */
            fun parseWithTables(body: String): Node? =
                try {
                    withTables.parse(body)
                } catch (_: IllegalArgumentException) {
                    // How commonmark gives up on a table; short rows are padded to the width of the header.
                    null
                }

            /** A stored body can always be read, even one written before [accept] limited its tables. */
            fun read(body: String): Node = parseWithTables(body) ?: withoutTables.parse(body)

            private fun parser(
                mentions: Boolean,
                vararg tables: Extension,
            ): Parser {
                val builder =
                    Parser
                        .builder()
                        // Registered before the extensions, so it only sees the links that were written as such.
                        .postProcessor(MarkWrittenLinks)
                        .extensions(listOf(*tables, StrikethroughExtension.create(), AutolinkExtension.create()))
                        .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
                if (mentions) builder.customInlineContentParserFactory(EscapedAtFactory)
                return builder.build()
            }
        }

        /** Depth first, in document order; [enter] answers whether to go into the children, [leave] follows them. */
        fun walk(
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
    }
}
