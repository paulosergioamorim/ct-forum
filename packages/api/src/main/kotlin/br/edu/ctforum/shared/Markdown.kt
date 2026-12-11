package br.edu.ctforum.shared

/** What the API says about a `body` it receives (AD-039). */
const val BODY_FORMAT =
    "Markdown: CommonMark with the GFM tables, strikethrough and automatic links. Outside code, HTML, images and bare addresses " +
        "of a scheme other than http, https or mailto are refused, and the address of a link with such a scheme is removed, " +
        "so the stored body can differ from this one."

/** The most characters of a preview (see [Markdown.preview]). */
const val MARKDOWN_PREVIEW_LENGTH = 200

/**
 * How the body of a post or a comment is read (AD-039): CommonMark with the GFM extensions tables, strikethrough and
 * automatic links.
 */
interface Markdown {
    /**
     * The body as it may be stored: the address of a link or of a reference definition with another scheme than `http`,
     * `https` or `mailto` is removed, its text kept and the rest of the body untouched (AD-039). Refused with 400: HTML
     * outside code (`html_not_allowed`), otherwise a Markdown image (`image_not_allowed`), such an address written bare
     * (`link_not_allowed`, AD-042), and tables with too many cells or a link that cannot be removed
     * (`validation_failed`). An edit calls this after its own checks, so authorship, state and window are answered first.
     */
    fun accept(body: String): String

    /**
     * The body as it reads: the displayed text, code included, without Markdown, link addresses, images or HTML, the
     * blocks and lines separated by one space. What previews show (the search reads the body as written, AD-076). Never
     * fails on a stored body.
     */
    fun plainText(body: String): String

    /**
     * The start of a text already read (see [plainText]): at most [MARKDOWN_PREVIEW_LENGTH] characters, without
     * leaving half of a character that takes two (an emoji). It does not read Markdown.
     */
    fun preview(text: String): String

    /**
     * The text the body displays as Markdown, code left out, where an `@nickname` may mention someone. Never fails on a
     * stored body.
     */
    fun mentionableText(body: String): String
}
