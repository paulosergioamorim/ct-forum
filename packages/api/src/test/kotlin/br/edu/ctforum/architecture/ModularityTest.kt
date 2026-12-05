package br.edu.ctforum.architecture

import br.edu.ctforum.ForumApiApplication
import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModules

/** Enforces the boundaries between modules (AD-047); `ContractArchitectureTest` covers the slices and the roots. Needs no Docker or Spring context. */
class ModularityTest {
    private val modules = ApplicationModules.of(ForumApiApplication::class.java)

    @Test
    fun `module boundaries hold`() {
        modules.verify()
    }
}
