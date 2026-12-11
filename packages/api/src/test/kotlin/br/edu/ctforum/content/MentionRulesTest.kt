package br.edu.ctforum.content

import br.edu.ctforum.content.internal.MarkdownImpl
import br.edu.ctforum.content.internal.MentionsImpl
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals

/** The pure rules of mentions, no Spring. */
class MentionRulesTest {
    private val markdown = MarkdownImpl()

    private fun nicknames(body: String) = MentionsImpl.mentionedNicknames(markdown, body)

    @Test
    fun `criterion 17 - a mention is an at sign at the start or after a non nickname character, without case`() {
        assertEquals(listOf("student"), nicknames("@Student"))
        assertEquals(listOf("student"), nicknames("(@student)"))
        assertEquals(listOf("student"), nicknames("oi,\n@STUDENT!"))
        assertEquals(listOf("student"), nicknames("@@student"))
        assertEquals(emptyList(), nicknames("a@student.com"))
        assertEquals(emptyList(), nicknames("a_@student"))
        assertEquals(emptyList(), nicknames("9@student"))
        assertEquals(listOf("student_x"), nicknames("@student_x"))
        assertEquals(emptyList(), nicknames("@ student, @, student"))
    }

    @Test
    fun `criterion 20 - the first ten users in order of appearance, repeats once, unknown names and the author out`() {
        val author = UUID.randomUUID()
        val owners = (1..12).associate { "u$it" to UUID.randomUUID() } + ("me" to author)
        val body = "@me @ghost @u1 @U1 " + (2..12).joinToString(" ") { "@u$it" }

        val mentioned = MentionsImpl.mentionedUsers(nicknames(body), owners, author, null)

        assertEquals((1..10).map { owners.getValue("u$it") }, mentioned.toList())
    }

    @Test
    fun `the person answered stays mentioned without taking one of the ten places`() {
        val owners = (1..12).associate { "u$it" to UUID.randomUUID() }
        val answered = owners.getValue("u1")
        val body = (1..12).joinToString(" ") { "@u$it" }

        val mentioned = MentionsImpl.mentionedUsers(nicknames(body), owners, UUID.randomUUID(), answered)

        assertEquals((1..11).map { owners.getValue("u$it") }, mentioned.toList())
    }

    @Test
    fun `criterion 24 - an edit adds the nicknames the body did not have, without case, in the new order`() {
        val added = MentionsImpl.addedNicknames(nicknames("@Ana @bia"), nicknames("@caio @ANA @duda @bia"))

        assertEquals(listOf("caio", "duda"), added)
        assertEquals(emptyList(), MentionsImpl.addedNicknames(nicknames("@ana"), nicknames("sem ninguém")))
    }
}
