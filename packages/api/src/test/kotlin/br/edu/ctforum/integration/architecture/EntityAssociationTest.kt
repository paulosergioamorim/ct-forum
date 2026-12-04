package br.edu.ctforum.integration.architecture

import br.edu.ctforum.support.IntegrationTest
import jakarta.persistence.EntityManagerFactory
import jakarta.persistence.metamodel.Attribute
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * AD-021: entities hold no Hibernate association (`@OneToMany`, `@ManyToOne`, `@OneToOne`, `@ManyToMany`,
 * `@ElementCollection`). Related data is loaded by batch queries. An exception goes in [allowed] as `Entity.attribute`
 * together with the plan or AD that justifies it.
 */
@IntegrationTest
class EntityAssociationTest {
    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private val allowed = emptySet<String>()

    private val associationTypes =
        setOf(
            Attribute.PersistentAttributeType.ONE_TO_MANY,
            Attribute.PersistentAttributeType.MANY_TO_ONE,
            Attribute.PersistentAttributeType.ONE_TO_ONE,
            Attribute.PersistentAttributeType.MANY_TO_MANY,
            Attribute.PersistentAttributeType.ELEMENT_COLLECTION,
        )

    @Test
    fun `no entity has a Hibernate association unless an AD justifies it`() {
        val entities = entityManagerFactory.metamodel.entities
        assertTrue(entities.size >= 7, "the metamodel looks empty: ${entities.map { it.name }}")
        val found =
            entities
                .flatMap { entity ->
                    entity.attributes.filter { it.persistentAttributeType in associationTypes }.map { "${entity.name}.${it.name}" }
                }.toSet()
        assertEquals(allowed, found, "associations found: $found (AD-021 asks for ids and batch loaders)")
    }
}
