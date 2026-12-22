package br.edu.ctforum.account

import br.edu.ctforum.account.internal.DeletionEmailPolicy
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan deletion-email S1, criterion 2. */
class DeletionEmailPolicyTest {
    @Test
    fun `criterion 2 - both parts say what happened, what to do and where to confirm`() {
        val message = DeletionEmailPolicy.message("https://forum.uni.edu.br/")

        assertEquals("Uma conta aguarda exclusão no Keycloak", message.subject)
        listOf(message.text, message.html).forEach {
            assertTrue("Uma conta foi apagada no fórum" in it, it)
            assertTrue("Exclua o usuário no console do Keycloak e confirme" in it, it)
            assertTrue("https://forum.uni.edu.br/admin/exclusion" in it, it)
        }
    }
}
