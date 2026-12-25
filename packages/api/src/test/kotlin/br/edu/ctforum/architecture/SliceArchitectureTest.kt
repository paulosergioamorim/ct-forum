package br.edu.ctforum.architecture

import com.tngtech.archunit.base.DescribedPredicate
import com.tngtech.archunit.base.DescribedPredicate.describe
import com.tngtech.archunit.base.DescribedPredicate.not
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent.violated
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices
import org.junit.jupiter.api.Test
import org.springframework.stereotype.Component
import kotlin.test.assertEquals

/**
 * The layout of the API (AD-111): slices `<slice>.{http,core,persistence,client}`, where a slice uses only `core` of
 * another, and `shared`, a library that uses no slice. Every rule is also run on `layoutfixture`, which breaks it.
 */
class SliceArchitectureTest {
    private val api = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages(API)
    private val fixture = ClassFileImporter().importPackages(FIXTURE)

    @Test
    fun `http is used by no other folder`() {
        httpIsUsedByNoOtherFolder(API).check(api)
        assertBrokenOnlyBy(httpIsUsedByNoOtherFolder(FIXTURE), "ClientUsingHttp", "CoreUsingHttp", "PersistenceUsingHttp")
    }

    @Test
    fun `http does not use persistence`() {
        httpDoesNotUsePersistence(API).check(api)
        assertBrokenOnlyBy(httpDoesNotUsePersistence(FIXTURE), "HttpUsingPersistence")
    }

    @Test
    fun `persistence uses no bean of core`() {
        persistenceUsesNoBeanOfCore(API).check(api)
        assertBrokenOnlyBy(persistenceUsesNoBeanOfCore(FIXTURE), "PersistenceUsingInterface", "PersistenceUsingService")
    }

    @Test
    fun `a slice uses only core of another`() {
        sliceUsesOnlyCoreOfAnother(API).check(api)
        assertBrokenOnlyBy(
            sliceUsesOnlyCoreOfAnother(FIXTURE),
            "UsingForeignClient",
            "UsingForeignHttp",
            "UsingForeignPersistence",
        )
    }

    @Test
    fun `slices form no cycle`() {
        packagesFormNoCycle("$API.(*)..").check(api)
        assertOneCycle(packagesFormNoCycle("$FIXTURE.(*).."), "cycleone", "cycletwo")
    }

    @Test
    fun `every class of a slice sits in one of its folders`() {
        classesSitInAFolder(API).check(api)
        assertBrokenOnlyBy(classesSitInAFolder(FIXTURE), "Loose", "OutsideTheFolders")
    }

    @Test
    fun `shared uses no slice`() {
        sharedUsesNoSlice(API).check(api)
        assertBrokenOnlyBy(sharedUsesNoSlice(FIXTURE), "SharedUsingSlice")
    }

    @Test
    fun `the partitions of shared form no cycle`() {
        packagesFormNoCycle("$API.shared.(*)..").check(api)
        assertOneCycle(packagesFormNoCycle("$FIXTURE.shared.(*).."), "error", "paging")
    }

    private fun httpIsUsedByNoOtherFolder(root: String): ArchRule =
        noClasses()
            .that()
            .resideInAnyPackage("$root..core..", "$root..persistence..", "$root..client..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("$root..http..")

    private fun httpDoesNotUsePersistence(root: String): ArchRule =
        noClasses()
            .that()
            .resideInAPackage("$root..http..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("$root..persistence..")

    private fun persistenceUsesNoBeanOfCore(root: String): ArchRule =
        noClasses()
            .that()
            .resideInAPackage("$root..persistence..")
            .should()
            .dependOnClassesThat(resideInAPackage("$root..core..").and(springBean))

    /** `post`, `comment` and `category` are slices too, beside what `content` itself holds. */
    private fun sliceUsesOnlyCoreOfAnother(root: String): ArchRule =
        classes().should(
            object : ArchCondition<JavaClass>("use only core of another slice") {
                override fun check(
                    origin: JavaClass,
                    events: ConditionEvents,
                ) {
                    for (dependency in origin.directDependenciesFromSelf) {
                        val target = dependency.targetClass.baseComponentType
                        val isClosed = resideInAnyFolder(root, "http", "persistence", "client").test(target)
                        if (isClosed && sliceOf(target) != sliceOf(origin)) events.add(violated(dependency, dependency.description))
                    }
                }
            },
        )

    private fun classesSitInAFolder(root: String): ArchRule =
        classes()
            .that()
            .resideOutsideOfPackage("$root.shared..")
            .and()
            .doNotHaveSimpleName("ForumApiApplication")
            .and()
            .doNotHaveSimpleName("ForumApiApplicationKt")
            .and(not(isIn(EVENTS_UNTIL_S2 + LISTENER_UNTIL_S2)))
            .should(ArchCondition.from(resideInAnyFolder(root, *FOLDERS.toTypedArray())))

    private fun sharedUsesNoSlice(root: String): ArchRule =
        noClasses()
            .that()
            .resideInAPackage("$root.shared..")
            .should()
            .dependOnClassesThat(resideInAPackage("$root..").and(not(resideInAPackage("$root.shared.."))))

    private fun packagesFormNoCycle(packages: String): ArchRule = slices().matching(packages).should().beFreeOfCycles()

    /** Directly in a folder of a slice, or of a slice of `content`. */
    private fun resideInAnyFolder(
        root: String,
        vararg folders: String,
    ): DescribedPredicate<JavaClass> {
        val packages = folders.flatMap { listOf("$root.*.$it", "$root.content.*.$it") }
        return JavaClass.Predicates.resideInAnyPackage(*packages.toTypedArray())
    }

    private fun isIn(names: Set<String>) = describe<JavaClass>("are in $names") { it.name in names }

    /** An interface a bean implements is a bean as well. */
    private val springBean =
        describe<JavaClass>("are Spring beans") { type ->
            (type.allSubclasses + type).any { it.isMetaAnnotatedWith(Component::class.java) }
        }

    private fun sliceOf(type: JavaClass) =
        type.packageName
            .split('.')
            .takeWhile { it !in FOLDERS }
            .joinToString(".")

    private fun assertBrokenOnlyBy(
        rule: ArchRule,
        vararg names: String,
    ) {
        val breakers = violationsInFixture(rule).map { FIRST_CLASS.find(it)?.groupValues?.get(1) ?: it }
        assertEquals(names.toSet(), breakers.toSet())
    }

    private fun assertOneCycle(
        rule: ArchRule,
        vararg names: String,
    ) {
        val cycle = violationsInFixture(rule).single()
        assertEquals(names.toList(), names.filter { "Slice $it" in cycle })
    }

    private fun violationsInFixture(rule: ArchRule): List<String> = rule.evaluate(fixture).failureReport.details

    private companion object {
        const val API = "br.edu.ctforum"
        const val FIXTURE = "layoutfixture"

        /** The class a violation is about is the first one it names. */
        val FIRST_CLASS = Regex("<$FIXTURE\\.[a-z.]*([A-Z]\\w*)")

        val FOLDERS = listOf("http", "core", "persistence", "client")

        /** Outside the folders because pending publications are stored by class name. S2 deletes the events and this set. */
        val EVENTS_UNTIL_S2 =
            setOf(
                "$API.account.AccountErased",
                "$API.content.CommentEdited",
                "$API.content.CommentPublished",
                "$API.content.PostEdited",
                "$API.content.PostPublished",
                "$API.moderation.CommentRemovedByModerator",
                "$API.moderation.PostRemovedByModerator",
                "$API.moderation.UserBanned",
                "$API.moderation.UserUnbanned",
            )

        /** Pending publications name the listener by its class too (V28). S2 deletes it and this name. */
        const val LISTENER_UNTIL_S2 = "$API.notification.internal.NotificationListener"
    }
}
