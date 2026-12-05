package br.edu.ctforum.architecture

import br.edu.ctforum.shared.internal.DomainEventsImpl
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import org.junit.jupiter.api.Test
import org.springframework.context.ApplicationEventPublisher
import kotlin.test.assertFailsWith

/** Plan notificacao-mencao criterion 16 (AD-036): events leave a module only through [DomainEventsImpl]. */
class EventPublisherArchitectureTest {
    private val classes = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("br.edu.ctforum")

    /** Depending on the interface, or on anything that is one (an `ApplicationContext`), is how a class gets to publish. */
    private fun noPublisherOutside(allowed: Class<*>?) =
        noClasses()
            .that()
            .doNotHaveFullyQualifiedName(allowed?.name ?: "")
            .should()
            .dependOnClassesThat()
            .areAssignableTo(ApplicationEventPublisher::class.java)

    @Test
    fun `criterion 16 - only DomainEvents uses ApplicationEventPublisher`() {
        noPublisherOutside(DomainEventsImpl::class.java).check(classes)
    }

    @Test
    fun `criterion 16 - the rule sees a class that uses it, so it is not vacuous`() {
        assertFailsWith<AssertionError> { noPublisherOutside(null).check(classes) }
    }
}
