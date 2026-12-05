package br.edu.ctforum.account

import br.edu.ctforum.account.internal.AccountExportResponse
import br.edu.ctforum.account.internal.ExportSection
import kotlin.reflect.full.primaryConstructor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExportSectionTest {
    @Test
    fun `criterion 4 - every data section of the export says where it came from and what it is for`() {
        val data = requireNotNull(AccountExportResponse::class.primaryConstructor).parameters.map { it.name } - "generatedAt" - "sections"

        assertEquals(data, ExportSection.entries.map { it.field })
        ExportSection.entries.forEach {
            assertTrue(it.source.isNotBlank(), "${it.field} has a source")
            assertTrue(it.purpose.isNotBlank(), "${it.field} has a purpose")
        }
    }
}
