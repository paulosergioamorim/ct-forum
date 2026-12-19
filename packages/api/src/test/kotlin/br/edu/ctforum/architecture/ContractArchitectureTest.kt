package br.edu.ctforum.architecture

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.domain.JavaMethod
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.reflect.KClass
import kotlin.reflect.full.declaredFunctions
import kotlin.reflect.full.declaredMemberProperties
import kotlin.reflect.full.isSubclassOf
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * AD-047: the root package of a unit (a module, or a slice of `content`) holds only contracts and data, everything else
 * lives in `<unit>.internal`, and an `internal` package is seen by its own unit alone.
 */
class ContractArchitectureTest {
    private val production =
        ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("br.edu.ctforum")

    private val fixtures = ClassFileImporter().importPackages("archfixture")

    @Test
    fun `roots hold only contracts and data`() = assertEquals(emptyList(), logicInRoots(production, EXCEPTIONS, ALLOWED_FUNCTIONS))

    @Test
    fun `an internal package is seen by its own unit alone`() {
        assertEquals(emptyList(), foreignInternalAccess(production))
        assertEquals(emptyList(), foreignInternalImports(File("src/main/kotlin/br")))
    }

    @Test
    fun `roots do not depend on any internal package`() = assertEquals(emptyList(), internalLeaksInRoots(production, EXCEPTIONS))

    @Test
    fun `an Impl lives in internal and implements the contract of its name`() = assertEquals(emptyList(), strayImpls(production))

    @Test
    fun `a contract declares only what another unit calls`() = assertEquals(emptyList(), uncalledContractFunctions(production))

    @Test
    fun `the root rule sees each kind of logic and lets contracts and data pass`() =
        assertEquals(
            listOf(
                "archfixture.other.Intruder",
                "archfixture.sample.BadDataObject",
                "archfixture.sample.BadDefault",
                "archfixture.sample.BadDto\$Companion",
                "archfixture.sample.BadFunctionsKt",
                "archfixture.sample.BadLambda\$Companion",
                "archfixture.sample.BadPolicy",
                "archfixture.sample.BadSealed",
                "archfixture.sample.BadService",
                "archfixture.sample.OutsideImpl",
            ),
            logicInRoots(fixtures),
        )

    @Test
    fun `a function allowed by name does not allow the rest of its file`() {
        val file = "archfixture.sample.BadFunctionsKt"
        assertTrue(file in logicInRoots(fixtures, allowed = mapOf(file to setOf("badFunction"))))
        assertFalse(file in logicInRoots(fixtures, allowed = mapOf(file to setOf("badFunction", "otherBadFunction"))))
    }

    @Test
    fun `the access rules see an intruder, a peeking slice and a leaking contract`() {
        assertEquals(
            listOf(
                "archfixture.other.Intruder -> archfixture.sample.internal.Hidden",
                "archfixture.sample.SliceReacher -> archfixture.sample.one.internal.OneDetail",
                "archfixture.sample.two.internal.Peeker -> archfixture.sample.internal.Hidden",
                "archfixture.sample.two.internal.Peeker -> archfixture.sample.one.internal.OneDetail",
            ),
            foreignInternalAccess(fixtures),
        )
        assertEquals(
            listOf(
                "archfixture.other.Intruder -> archfixture.sample.internal.Hidden",
                "archfixture.sample.LeakingContract -> archfixture.sample.internal.Hidden",
                "archfixture.sample.SliceReacher -> archfixture.sample.one.internal.OneDetail",
            ),
            internalLeaksInRoots(fixtures),
        )
    }

    @Test
    fun `the import rule sees a foreign constant`() =
        assertTrue(
            "archfixture.sample.two -> archfixture.sample.one.internal.ONE_LIMIT" in
                foreignInternalImports(File("src/test/kotlin/archfixture")),
        )

    @Test
    fun `the naming rule sees an Impl outside internal and one without its contract`() =
        assertEquals(
            listOf("archfixture.sample.OutsideImpl", "archfixture.sample.internal.LonelyImpl"),
            strayImpls(fixtures),
        )

    @Test
    fun `the call rule sees a function nobody else calls`() {
        val uncalled = uncalledContractFunctions(fixtures)
        assertTrue("archfixture.sample.Called.unused" in uncalled)
        assertFalse("archfixture.sample.Called.used" in uncalled)
        assertFalse("archfixture.sample.Called.usedWithDefault" in uncalled)
    }

    /** Functions of root interfaces that no class of another unit calls or references. */
    private fun uncalledContractFunctions(classes: JavaClasses) =
        classes
            .filter { it.isInterface && !isInternal(it) }
            .flatMap { contract ->
                contract.methods
                    .filterNot { it.reflect().isSynthetic }
                    .filter { method -> callsOf(contract, method).none { unitOf(it.originOwner) != unitOf(contract) } }
                    .map { "${contract.name}.${it.name}" }
            }.filterNot { it in WAITING_FOR_FIRST_CALLER }
            .sorted()

    /** A call that leaves an argument out goes through the `$default` stub the compiler adds beside the function. */
    private fun callsOf(
        contract: JavaClass,
        method: JavaMethod,
    ) = method.accessesToSelf + contract.methods.filter { it.name == "${method.name}\$default" }.flatMap { it.accessesToSelf }

    /** Read from the sources, because a `const val` of another unit leaves no dependency in the bytecode. */
    private fun foreignInternalImports(sources: File): List<String> =
        sources
            .walk()
            .filter { it.extension == "kt" }
            .flatMap { file ->
                val lines = file.readLines()
                val unit = unitOf(lines.first { it.startsWith("package ") }.removePrefix("package "))
                lines
                    .filter { it.startsWith("import ") && ".internal." in it }
                    .map { it.removePrefix("import ").substringBefore(" as ") }
                    // Only the code under analysis: libraries have `internal` packages of their own.
                    .filter { it.substringBefore('.') == unit.substringBefore('.') && unitOf(it) != unit }
                    .map { "$unit -> $it" }
            }.distinct()
            .sorted()
            .toList()

    private fun logicInRoots(
        classes: JavaClasses,
        exceptions: Set<String> = emptySet(),
        allowed: Map<String, Set<String>> = emptyMap(),
    ) = rootClasses(classes, exceptions)
        .filterNot { isContractOrData(it.reflect(), allowed[it.name].orEmpty()) }
        .map { it.name }
        .sorted()

    private fun internalLeaksInRoots(
        classes: JavaClasses,
        exceptions: Set<String> = emptySet(),
    ) = dependencies(rootClasses(classes, exceptions)) { _, target -> isInternal(target) }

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
        exceptions: Set<String> = emptySet(),
    ) = classes.filter { !isInternal(it) && it.name !in exceptions }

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
    private fun unitOf(type: JavaClass) = unitOf(type.packageName)

    private fun unitOf(name: String) = name.split('.').takeWhile { it != "internal" }.joinToString(".")

    private fun isContractOrData(
        type: Class<*>,
        allowedFunctions: Set<String>,
    ): Boolean {
        if (type.isAnonymousClass || type.isLocalClass) return true
        return when (type.getAnnotation(Metadata::class.java)?.kind) {
            // A file of top-level declarations: constants have no method.
            FILE -> type.declaredMethods.all { it.isSynthetic || it.name in allowedFunctions }

            SYNTHETIC -> true

            else -> isDeclaration(type)
        }
    }

    private fun isDeclaration(type: Class<*>): Boolean {
        if (type.isEnum || type.isAnnotation) return true
        val kotlin = type.kotlin
        return when {
            kotlin.isCompanion || kotlin.objectInstance != null -> holdsNoLogic(kotlin)
            type.isInterface -> type.declaredMethods.none { it.isDefault && !it.isSynthetic }
            kotlin.isData -> true
            else -> kotlin.isSealed && holdsNoLogic(kotlin)
        }
    }

    /** No function of its own, neither declared nor held as a value. */
    private fun holdsNoLogic(type: KClass<*>) =
        type.declaredFunctions.all { it.name in GENERATED } &&
            type.declaredMemberProperties.none { (it.returnType.classifier as? KClass<*>)?.isSubclassOf(Function::class) == true }

    private companion object {
        const val FILE = 2
        const val SYNTHETIC = 3

        /** What a `data object` gets from the compiler. */
        val GENERATED = setOf("equals", "hashCode", "toString")

        val EXCEPTIONS =
            listOf("ForumApiApplication", "shared.UuidEntity", "shared.ApiException", "shared.ApiException\$Companion")
                .map { "br.edu.ctforum.$it" }
                .toSet()

        /** Contract functions that no other unit calls yet (AD-108): delete an entry when its first caller lands. */
        val WAITING_FOR_FIRST_CALLER = setOf("br.edu.ctforum.email.EmailSender.send")

        /** The top-level functions a root may hold, by file: only these, not whatever else the file gets (AD-047). */
        val ALLOWED_FUNCTIONS =
            mapOf(
                "br.edu.ctforum.ForumApiApplicationKt" to setOf("main"),
                "br.edu.ctforum.shared.CursorPageKt" to setOf("nextCursor"),
                "br.edu.ctforum.shared.JwtSubjectKt" to setOf("getSubjectId"),
                "br.edu.ctforum.shared.PageLimitKt" to setOf("limitOf"),
                "br.edu.ctforum.shared.RoutedPathKt" to setOf("routedPath"),
                "br.edu.ctforum.shared.StaffKt" to setOf("isStaff"),
            )
    }
}
