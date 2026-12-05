package br.edu.ctforum.architecture

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import org.junit.jupiter.api.Test
import kotlin.reflect.full.companionObject
import kotlin.reflect.full.declaredFunctions
import kotlin.test.assertEquals

/**
 * AD-047: the root package of a unit (a module, or a slice of `content`) holds only contracts and data, everything else
 * lives in `<unit>.internal`, and an `internal` package is seen by its own unit alone.
 */
class ContractArchitectureTest {
    private val production =
        ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("br.edu.ctforum")

    private val fixtures = ClassFileImporter().importPackages("archfixture")

    @Test
    fun `roots hold only contracts and data`() = assertEquals(emptyList(), logicInRoots(production, PENDING, EXCEPTIONS))

    @Test
    fun `an internal package is seen by its own unit alone`() = assertEquals(emptyList(), foreignInternalAccess(production))

    @Test
    fun `roots do not depend on any internal package`() = assertEquals(emptyList(), internalLeaksInRoots(production, PENDING, EXCEPTIONS))

    @Test
    fun `an Impl lives in internal and implements the contract of its name`() = assertEquals(emptyList(), strayImpls(production))

    @Test
    fun `the root rule sees each kind of logic and lets contracts and data pass`() =
        assertEquals(
            listOf(
                "archfixture.other.Intruder",
                "archfixture.sample.BadDto\$Companion",
                "archfixture.sample.BadFunctionsKt",
                "archfixture.sample.BadPolicy",
                "archfixture.sample.BadService",
                "archfixture.sample.StrayImpl",
            ),
            logicInRoots(fixtures, emptySet(), emptySet()),
        )

    @Test
    fun `the access rules see an intruder and a leaking contract`() {
        assertEquals(
            listOf("archfixture.other.Intruder -> archfixture.sample.internal.Hidden"),
            foreignInternalAccess(fixtures),
        )
        assertEquals(
            listOf("archfixture.sample.LeakingContract -> archfixture.sample.internal.Hidden"),
            internalLeaksInRoots(fixtures, setOf("archfixture.other"), emptySet()),
        )
    }

    @Test
    fun `the naming rule sees an Impl out of place`() = assertEquals(listOf("archfixture.sample.StrayImpl"), strayImpls(fixtures))

    private fun logicInRoots(
        classes: JavaClasses,
        pending: Set<String>,
        exceptions: Set<String>,
    ) = rootClasses(classes, pending, exceptions).filterNot { isContractOrData(it.reflect()) }.map { it.name }.sorted()

    private fun internalLeaksInRoots(
        classes: JavaClasses,
        pending: Set<String>,
        exceptions: Set<String>,
    ) = dependencies(rootClasses(classes, pending, exceptions)) { _, target -> isInternal(target) }

    private fun foreignInternalAccess(classes: JavaClasses) =
        dependencies(classes) { origin, target -> isInternal(target) && unitOf(origin) != unitOf(target) }

    private fun strayImpls(classes: JavaClasses) =
        classes
            .filter { it.simpleName.endsWith("Impl") }
            .filterNot { impl ->
                val contract = "${unitOf(impl)}.${impl.simpleName.removeSuffix("Impl")}"
                isInternal(impl) && impl.allRawInterfaces.any { it.name == contract }
            }.map { it.name }
            .sorted()

    private fun rootClasses(
        classes: JavaClasses,
        pending: Set<String>,
        exceptions: Set<String>,
    ) = classes.filter { !isInternal(it) && unitOf(it) !in pending && it.name !in exceptions }

    private fun dependencies(
        origins: Iterable<JavaClass>,
        forbidden: (JavaClass, JavaClass) -> Boolean,
    ) = origins
        .flatMap { origin -> origin.directDependenciesFromSelf.map { origin to it.targetClass.baseComponentType } }
        // Only the code under analysis: libraries have `internal` packages of their own (`kotlin.jvm.internal`).
        .filter { (origin, target) -> rootPackage(origin) == rootPackage(target) && forbidden(origin, target) }
        .map { (origin, target) -> "${origin.name.substringBefore('$')} -> ${target.name.substringBefore('$')}" }
        .distinct()
        .sorted()

    private fun rootPackage(type: JavaClass) = type.packageName.substringBefore('.')

    private fun isInternal(type: JavaClass) = "internal" in type.packageName.split('.')

    /** `content.post.internal.x` and `content.post` are the unit `content.post`. */
    private fun unitOf(type: JavaClass) =
        type.packageName
            .split('.')
            .takeWhile { it != "internal" }
            .joinToString(".")

    private fun isContractOrData(type: Class<*>): Boolean {
        if (type.isAnonymousClass || type.isLocalClass) return true
        return when (type.getAnnotation(Metadata::class.java)?.kind) {
            // A file of top-level declarations: constants have no method.
            FILE -> type.declaredMethods.all { it.isSynthetic }

            SYNTHETIC -> true

            else -> (type.isInterface && !isCompanion(type)) || type.isEnum || isData(type)
        }
    }

    private fun isData(type: Class<*>): Boolean {
        val kotlin = type.kotlin
        return if (kotlin.isCompanion) kotlin.declaredFunctions.isEmpty() else kotlin.isData || kotlin.isSealed
    }

    private fun isCompanion(type: Class<*>) =
        type.enclosingClass
            ?.kotlin
            ?.companionObject
            ?.java == type

    private companion object {
        const val FILE = 2
        const val SYNTHETIC = 3

        /** Units not converted yet; the list ends empty. */
        val PENDING =
            listOf("content", "content.category", "content.post", "content.comment", "moderation", "notification")
                .plus(listOf("security", "shared", "docs", "health"))
                .map { "br.edu.ctforum.$it" }
                .toSet()

        val EXCEPTIONS =
            listOf("ForumApiApplication", "ForumApiApplicationKt", "shared.UuidEntity", "shared.ApiException")
                .plus(listOf("shared.JwtSubjectKt", "shared.StaffKt"))
                .map { "br.edu.ctforum.$it" }
                .toSet()
    }
}
