package br.edu.ctforum.content.core

import br.edu.ctforum.profile.core.ProfileService
import br.edu.ctforum.shared.markdown.Markdown
import org.springframework.stereotype.Component
import java.util.UUID

/** Turns the `@nickname`s of a body into users at the moment it is written, so a later change of nickname does not move the mention. */
@Component
class Mentions(
    private val profiles: ProfileService,
    private val markdown: Markdown,
) {
    /**
     * The users [body] mentions, in the order of the body: nicknames nobody holds and the author are left out, and at
     * most 10 count, not counting [repliedToSub], whom a comment answers. For an edit, give the [previousBody]: only
     * what was added is resolved. One query however many are mentioned, and none for a body without `@`.
     */
    fun resolve(
        body: String,
        authorSub: UUID,
        repliedToSub: UUID? = null,
        previousBody: String? = null,
    ): Set<UUID> {
        val written = mentionedNicknames(markdown, body)
        val nicknames = previousBody?.let { addedNicknames(mentionedNicknames(markdown, it), written) } ?: written
        return mentionedUsers(nicknames, profiles.findSubsByNickname(nicknames.toSet()), authorSub, repliedToSub)
    }

    /** The rules of mentions, with no I/O: the unit tests call them directly. */
    companion object {
        /** How many people one body can notify (criterion 20). */
        const val MAX_MENTIONS = 10

        private val MENTION = Regex("(?<![A-Za-z0-9_])@([A-Za-z0-9_]+)")

        /**
         * The nicknames a body mentions, lowercased, each once, in the order they first appear (criteria 17 and 20): in the
         * text the body displays as Markdown ([Markdown.mentionableText], so code mentions nobody), an `@` at the start or
         * after a character outside `[A-Za-z0-9_]`, followed by the longest run of those characters.
         */
        fun mentionedNicknames(
            markdown: Markdown,
            body: String,
        ): List<String> =
            MENTION
                .findAll(markdown.mentionableText(body))
                .map { it.groupValues[1].lowercase() }
                .distinct()
                .toList()

        /**
         * What an edit added (criterion 24): the nicknames of [after] that [before] did not have, in the order of [after].
         * It compares what is written, not who holds it, so a mention that stays is never read again: its nickname may
         * have found an owner, or another one, since (criterion 23).
         */
        fun addedNicknames(
            before: List<String>,
            after: List<String>,
        ): List<String> {
            val kept = before.toSet()
            return after.filterNot { it in kept }
        }

        /**
         * Who a body mentions (criteria 19 and 20): [nicknames] in order of appearance, the ones that belong to nobody and
         * the author left out, then the first [MAX_MENTIONS]. [repliedToSub], whom a comment answers, is told by the reply:
         * when mentioned it stays in the result without taking one of those places.
         */
        fun mentionedUsers(
            nicknames: List<String>,
            ownerOf: Map<String, UUID>,
            authorSub: UUID,
            repliedToSub: UUID?,
        ): Set<UUID> {
            val found = nicknames.mapNotNull { ownerOf[it] }.filter { it != authorSub }.distinct()
            val counted = found.filter { it != repliedToSub }.take(MAX_MENTIONS).toSet()
            return found.filter { it == repliedToSub || it in counted }.toCollection(LinkedHashSet())
        }
    }
}
