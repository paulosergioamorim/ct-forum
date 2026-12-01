# Module boundaries (partitions) in a Spring Boot + Kotlin application

Verification date: 2026-11-30. Versions were read from Maven Central `maven-metadata.xml` files (primary) unless stated otherwise.

## 1. Spring Modulith: version, Boot 4 compatibility, how it works, Kotlin caveats

### Takeaway
Spring Modulith 2.2.0 is the current GA, and the 2.x line is built on Spring Boot 4 / Framework 7. Modules are the direct sub-packages of the main application package. `ApplicationModules.of(App::class.java).verify()` fails on cycles, on access to internal types, and on dependencies outside `allowedDependencies`. In Kotlin, `package-info.java` does not exist, so metadata goes on a placeholder class.

### Cited Findings
**Versions and compatibility**
- `spring-modulith-core` on Maven Central: latest and release = 2.2.0, lastUpdated 2026-11-19. Recent versions: 2.0.9, 2.0.10, 2.1.0 to 2.1.3, 2.2.0-M1, M2, RC1, 2.2.0. — [Maven Central metadata](https://repo1.maven.org/maven2/org/springframework/modulith/spring-modulith-core/maven-metadata.xml)
- GitHub releases (dates without year): 2.2.0, 2.1.3 and 2.0.10 on 19 Nov; 2.2 RC1 on 23 Oct. 2.2.0 upgrades to Spring Boot 4.2.0 and Spring Framework 7.1. 2.1.3 is on Boot 4.1.3. 2.0.10 is on Boot 4.0.10. 1.4.14 shows no Boot 4 mention. — [GitHub releases](https://github.com/spring-projects/spring-modulith/releases)
- Spring Boot latest GA is 4.2.0 (2026-11-19), preceded by 4.1.0 to 4.1.3. — [Maven Central, spring-boot](https://repo1.maven.org/maven2/org/springframework/boot/spring-boot/maven-metadata.xml)
- Spring Modulith 2.0 GA (2025-11-21) was the first release on the Boot 4 / Framework 7 baseline. The post names only these 2.0 changes: structure verification on startup (issue #1287), nullness verification moved to jSpecify, and removal of the deprecated `@ApplicationEventListener`. It also lists the event publication lifecycle overhaul, Jackson 3 support, and module descriptions taken from `package-info.java` Javadoc. — [Spring blog, 2.0 GA](https://spring.io/blog/2025/11/21/spring-modulith-2-0-ga-1-4-5-and-1-3-11-released/)
- Rule of thumb from the release notes: 2.0.x pairs with Boot 4.0.x, 2.1.x with Boot 4.1.x, 2.2.x with Boot 4.2.x. This matches the Boot upgrade lines in the GitHub releases above. The 1.x line targets Boot 3, which I did not verify. 1.4.14 shows no Boot 4 mention.
- Kotlin is not mentioned in the 2.x release notes I could read (GitHub release summaries and the 2.0 blog post). — same sources as above
- Spring Boot is the Boot line this project would follow. I could not read a Spring Boot 4.x Kotlin baseline page. Kotlin stdlib latest on Maven Central is 2.5.0-RC2 (2026-11-25), which is not necessarily the stable line. — [Maven Central, kotlin-stdlib](https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/maven-metadata.xml)

**Module definition**
- "By default, each direct sub-package of the main package is considered an application module package." A module with no sub-packages is "simple", and its API is all public types in the package. — [Modulith reference, fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- With sub-packages, the base package is the API. Sub-packages such as `order.internal` are internal. The reference admits the Java compiler cannot stop illegal references when internal types must be public. — same page
- Kotlin entry point: `ApplicationModules.of(Application::class.java)`. — same page

**What `verify()` checks** (documented)
1. No cycles at module level (the dependencies must form a DAG).
2. Access only through API packages. Dependencies into internals of Open modules are allowed.
3. Optional: only explicitly allowed module dependencies, via `@ApplicationModule(allowedDependencies = ...)`.
- If the jMolecules ArchUnit library is on the classpath, its DDD and architecture rules also run. `verify(...)` and `detectViolations(...)` accept `VerificationOptions`, for example `withAdditionalVerifications(...)` with jMolecules hexagonal rules. — [Verification page](https://docs.spring.io/spring-modulith/reference/verification.html)
- Exclusions use ArchUnit package matchers, for example `ApplicationModules.of(App.class, JavaClass.Predicates.resideInAPackage("com.example.db"))`. — [fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- A runtime verifier exists: it runs at startup and stops the app if violations exist, and only runs when `spring.modulith.runtime.verification-enabled=true` (needs the `spring-modulith-runtime` jar). This is a search-tool summary of the runtime page, not read directly. — [Runtime page](https://docs.spring.io/spring-modulith/reference/runtime.html), summarized via search result

**Annotations**
- `@ApplicationModule(allowedDependencies = "order")` on `package-info.java` limits references to the `order` module (plus code not assigned to any module). — [fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- `@NamedInterface("spi")` on a sub-package exposes it. Reference with `"order :: spi"`. `"order :: *"` covers all declared named interfaces but not the base package. `"order :: **"` covers the base package and all named interfaces. — same page
- Open modules: `@ApplicationModule(type = Type.OPEN)` allows access to internals. The docs say it is intended for existing code bases "gradually moving" to the recommended packaging. — same page
- Nested modules (since 1.3): packages annotated with `@ApplicationModule` inside a module. Nested code is visible only to the parent and to sibling nested modules, and may use parent internals. — same page

**Kotlin caveats**
- Docs: "As, for example, Kotlin lacks support for that file [package-info.java], you can also use the annotation on a single type located in the application module's root package." Example: `@ApplicationModule(allowedDependencies = ["order"]) class ModuleMetadata {}`. For named interfaces the class also needs `@PackageInfo`. — [fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html) (the Kotlin snippet in the docs was summarized by the fetch tool, so check the exact syntax)
- Community write-up (codecentric, 2025-01-14): `@PackageInfo` is needed in Kotlin. The class name is irrelevant. The `@NamedInterface` name is optional (the package name is the default). In hexagonal layouts, two `inbound` packages (domain and adapters) are both exposed unless each gets a distinct name. `type = OPEN` is useful as a temporary migration aid. Opinion and tutorial, not official. — [codecentric](https://www.codecentric.de/en/knowledge-hub/blog/modularization-the-easy-way-spring-modulith-with-kotlin-and-hexagonal-architecture)
- Kotlin has no package-private. Types default to public, and `internal` is module-wide (see section 3). This means Modulith verification (a bytecode-level check on packages) is the only enforcement of "internal sub-package" access inside a single Gradle module. — [Kotlin visibility docs](https://kotlinlang.org/docs/visibility-modifiers.html); [VirtusLab 2019, opinion](https://virtuslab.com/blog/backend/on-the-missing-package-private-or-why-java-is-better-than-kotlin-in-this-regard/)
- The verification page shows Kotlin only for the basic `verify()` call. The `VerificationOptions` examples are Java only. — [Verification page](https://docs.spring.io/spring-modulith/reference/verification.html)

**Documentation generation**
- `Documenter` writes Asciidoc snippets: C4 component diagrams (PlantUML) via `writeModulesAsPlantUml()`, per-module diagrams via `writeIndividualModulesAsPlantUml()`, "Application Module Canvases" via `writeModuleCanvases()`, and an aggregating `all-docs.adoc`. UML style is available with `DiagramOptions.defaults().withStyle(DiagramStyle.UML)`. Output goes by default to `spring-modulith-docs` in the build folder. Canvases list base package, Spring components, aggregate roots, published and consumed events, and configuration properties. — [Documentation page](https://docs.spring.io/spring-modulith/reference/documentation.html)

### Inferences
- Boot 4.2.x pairs with Modulith 2.2.x. A project already on Boot 4.x should use Modulith 2.x, matching the minor line to Boot's (2.2.0 for Boot 4.2.0).
- A Kotlin project will need one `ModuleMetadata.kt` per module only where it declares `allowedDependencies`, `@NamedInterface` or `Type.OPEN`. Plain module detection and cycle checks need no metadata.
- Because internal types in Kotlin are public by default, "everything in the module's root package is API" and "put implementation in a sub-package" is the convention Modulith enforces. This works the same in Kotlin and Java.

### Gaps
- No Kotlin-specific GitHub issue on Modulith was found (search tool returned none). Known Kotlin quirks may exist in the issue tracker, which I did not search directly.
- I could not read the 2.1 and 2.2 "what's new" posts in full, so I cannot rule out new Kotlin-relevant features.
- The `verification.html` page was read via summaries. The startup verification property comes from a search summary and was not confirmed on the runtime page directly.
- The Spring Boot 4.x minimum Kotlin and Java versions were not verified.

## 2. ArchUnit: rules, Kotlin guidance, comparison and combination with Modulith

### Takeaway
ArchUnit is a general bytecode-based rules library (slices, layers, package dependencies). Spring Modulith already uses ArchUnit internally and adds module-aware rules. They combine well. ArchUnit has no official Kotlin guide, and Kotlin-specific constructs (visibility, companion objects) need custom care. Konsist is the Kotlin-native alternative.

### Cited Findings
- Latest ArchUnit on Maven Central: 1.5.1 (2026-09-25); previous 1.5.0, 1.4.x. — [Maven Central, archunit](https://repo1.maven.org/maven2/com/tngtech/archunit/archunit/maven-metadata.xml)
- Slice rules: `slices().matching("..myapp.(*)..").should().beFreeOfCycles()`, and `slices().matching("..myapp.(**).service..").should().notDependOnEachOther()`. — [ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html)
- Package rule: `noClasses().that().resideInAPackage("..source..").should().dependOnClassesThat().resideInAPackage("..foo..")`. — same guide
- Layers: `layeredArchitecture().consideringAllDependencies().layer("Controller").definedBy("..controller..")...whereLayer("Service").mayOnlyBeAccessedByLayers("Controller")`. Also `onionArchitecture()` with `domainModels`, `domainServices`, `applicationServices`, `adapter(...)`. — same guide
- `FreezingArchRule.freeze(rule)` records existing violations in a store and reports only new ones. This is useful for adopting rules on a codebase that already has violations. Store config lives in `archunit.properties`. — same guide
- `ImportOption.Predefined.DO_NOT_INCLUDE_TESTS` and `@AnalyzeClasses(importOptions = ...)` exclude test classes. — same guide
- Kotlin: ArchUnit analyses bytecode. No official Kotlin section was found. Secondary sources report that Kotlin-specific constructs (extensions, data classes, operators) are hard to validate, and that the compiler's generated overloads and nested `Companion` classes show up in bytecode. One Slack thread reports a private companion compiles to a package-private `Companion` class. This is anecdotal. — [ProAndroidDev, ArchUnit vs Konsist](https://proandroiddev.com/archunit-vs-konsist-why-did-we-need-another-linter-972c4ff2622d) (via search snippet); [Kotlin Slack thread](https://slack-chats.kotlinlang.org/t/501759/1-i-notice-that-when-i-declare-a-private-companion-object-th)
- Kotlin `internal` can be tightened with ArchUnit custom rules that read the `kotlin.Metadata` annotation and `KClass.visibility`. Example by an individual developer, 2020, example project and not a published library: rules that public classes must not use internal classes in sub-packages. — [dev.to, kkocel](https://dev.to/0xkkocel/improving-kotlin-s-internal-with-archunit-4b3g)
- Konsist: Kotlin-native structural linter; it checks declarations (names, packages, visibility, annotations) and layer dependencies via `assertArchitecture`. It works with JUnit4/5 and Kotest. Docs describe it as approaching 1.0 and note package-defined layers suit it, while build modules can enforce module-defined layers. — [Konsist docs](https://docs.konsist.lemonappdev.com/)
- Combination: Modulith's own `verify()` is ArchUnit-based. `withAdditionalVerifications` lets extra checks (jMolecules rules) run inside `verify()`. A third-party project, `spring-modulith-module-archunit`, claims to ease custom ArchUnit rules over modules. I did not verify its details. — [Verification page](https://docs.spring.io/spring-modulith/reference/verification.html); [context7 listing](https://context7.com/clutcher/spring-modulith-module-archunit/llms.txt)

### Inferences
- Comparison: Modulith verification answers "do modules respect each other's API / acyclic / allowed list" with zero rule-writing, using the module model. ArchUnit answers arbitrary package or class rules (layering inside a module, "domain must not import Spring", naming). They are complementary: Modulith for inter-module, ArchUnit for intra-module layers.
- Both run as ordinary JUnit tests, so they can sit side by side in the same test source set with no conflict (both read the same bytecode).
- `slices().matching("..app.(*)..")` in ArchUnit is roughly a hand-written subset of Modulith's cycle check, so adding it next to Modulith is redundant.
- For Kotlin, exclude generated and synthetic classes (companion, lambdas) or confine rules to package-level dependency checks, which are insensitive to these details.

### Gaps
- ArchUnit's Kotlin-specific GitHub issues were not found (search returned none directly relevant). Companion object handling is described only by secondary and anecdotal sources.
- Konsist's latest version and Spring Boot 4 compatibility were not confirmed.

## 3. Gradle multi-module as the strongest boundary

### Takeaway
Separate Gradle modules turn boundaries into compile errors, and the only way Kotlin `internal` becomes meaningful. The cost is more build files, slower configuration, and friction. For a small single-team app it is usually overkill. Prefer `implementation` over `api`.

### Cited Findings
- Kotlin `internal`: "visible within the same module", where a module is "a set of Kotlin files compiled together": an IntelliJ module, a Maven project, or a Gradle source set (tests can see `main` internals). So `internal` is per compilation module, not per package. — [Kotlin visibility docs](https://kotlinlang.org/docs/visibility-modifiers.html)
- Kotlin has no package-private. Feature request KT-29227 exists. I found no official status update. — [Kotlin Discussions thread](https://discuss.kotlinlang.org/t/kotlin-to-support-package-protected-visibility/1544); [VirtusLab 2019](https://virtuslab.com/blog/backend/on-the-missing-package-private-or-why-java-is-better-than-kotlin-in-this-regard/)
- VirtusLab argues (opinion) that Kotlin devs must either make shared classes public or create a module per internal implementation, which scales poorly. — same VirtusLab post
- Gradle: "Prefer the `implementation` configuration over `api` when possible." `api` dependencies leak to consumers' compile classpath. Use `api` only when a dependency's types appear in your public ABI (supertypes, public method parameters, public fields, public annotations). `implementation` gives fewer recompilations and a smaller consumer classpath. — [Gradle java_library plugin docs](https://docs.gradle.org/current/userguide/java_library_plugin.html)
- Comparison (bootify author, Nov 2025, opinion): multi-module gives "real, logical modules" and makes imports outside declared dependencies technically impossible, but has higher setup effort, needs more build file adjustment, and access to internal classes still relies on coding guidelines unless combined with visibility. Modulith is closer to a monolith with lower learning and configuration effort, but modules are not separate build units. — [dev.to / bootify](https://dev.to/tleipzig/spring-modulith-vs-multi-module-projects-advantages-and-disadvantages-55l)
- Konsist docs: package-defined layers are for single-module checks. For layers defined by modules, the build system can enforce dependencies. — [Konsist docs](https://docs.konsist.lemonappdev.com/)

### Inferences
- A common pattern is: a Gradle module for each module's `api` (public contract) and one for its implementation, using `internal` in the implementation module. This is stronger than Modulith but doubles the module count. This is my inference, not a cited recommendation.
- Spring Modulith and Gradle modules are not mutually exclusive: Modulith verifies packages across the combined classpath. Modules inside a Gradle subproject are still seen as packages of the main application class.
- Spring component scanning and Spring Boot application class placement mean the application (`bootRun`) module must depend on all feature modules.

### Gaps
- No quantified build-cost data (configuration time, CI time) was found. Claims about cost are qualitative.
- No primary source from Oliver Drotbohm on "why packages rather than Gradle modules" was found in the searches.
- KT-29227 current status not verified.

## 4. Convention vs enforcement: erosion and minimal enforcement for a small team

### Takeaway
Sources agree (as opinion/anecdote, not studies) that boundaries not checked in the build tend to erode, and that a failing test in CI is the pragmatic minimum. For a small team, one `verify()` test plus a couple of ArchUnit rules is enough.

### Cited Findings
- Thoughtworks (Harmel-Law and Gall, 2026-07-17, opinion): enterprise systems tend to decay into a "Big Ball of Mud", internal boundaries go unenforced, and AI agents "may erase encapsulation unless harnesses enforce boundaries." — [Thoughtworks](https://www.thoughtworks.com/insights/blog/architecture/modularity-mortality-importance-skin-game)
- Search-summary guidance across practitioner and tool docs (Python import-linter template, .NET Modulus, Elixir ArchTest): shortcuts erode boundaries, enforcement must fail the build in CI, start with the most critical boundaries. These are tool docs and blogs, not studies. — [Python template guide](https://platform-django-template.readthedocs.io/en/latest/4-guides/module-boundary-enforcement.html); [Modulus](https://adamwyatt34.github.io/Modulus/testing/architecture-tests.html)
- Modulith test page: heavy bean dependencies across modules "is usually a sign of high coupling" and candidates for domain events. — [Testing page](https://docs.spring.io/spring-modulith/reference/testing.html)
- Reference docs: Open modules and `FreezingArchRule` are the documented ways to adopt rules on code that already violates them. — [fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html); [ArchUnit guide](https://www.archunit.org/userguide/html/000_Index.html)

### Inferences
- Minimal effective set for a solo/small team (my synthesis): (1) one JUnit test calling `ApplicationModules.of(App::class.java).verify()`; (2) `allowedDependencies` only on modules where a dependency direction matters; (3) optionally a `Documenter` test to generate diagrams; (4) run in CI; (5) defer Gradle modules until a boundary is repeatedly violated or teams grow.
- Starting the project greenfield means no need for Open modules or freezing.

### Gaps
- No empirical study on erosion rates in single-module Spring apps was found. Evidence is anecdotal.

## 5. Module integration tests (`@ApplicationModuleTest`) and whether they pay off

### Takeaway
`@ApplicationModuleTest` bootstraps only one module's beans (plus optional dependencies), like a scoped `@SpringBootTest`. It is useful but optional, and for a small project plain `verify()` plus ordinary Boot slice tests usually suffice.

### Cited Findings
- `@ApplicationModuleTest` runs an integration test "similar to what `@SpringBootTest` would have achieved but with the bootstrap actually limited to the application module the test resides in", limiting auto-configuration, component and entity scanning. Requires `spring-modulith-starter-test` and the test class in the module package or a sub-package. — [Testing page](https://docs.spring.io/spring-modulith/reference/testing.html)
- Bootstrap modes: `STANDALONE` (default, current module only), `DIRECT_DEPENDENCIES`, `ALL_DEPENDENCIES`. — same page
- Cross-module bean references fail the bootstrap if those modules are not included. The docs say mocking target beans (`@MockitoBean`) is usually better than widening the scope. — same page
- `Scenario` API supports event-driven tests (`publish(...).andWaitForEventOfType(...)`), with Kotlin snippets in the docs. Scenario state changes run in a new transaction and are never rolled back. — same page
- `@ModuleSlicing` combines module slicing with Boot slice annotations and underpins `@ApplicationModuleTest`. Change-aware test execution (`spring-modulith-junit`) backs off when run from an IDE or when classpath resources changed. — same page
- 2.2.0 and 2.1.2 include a fix for `@ApplicationModuleTest` on `@Nested` classes under Boot 4.2. — [GitHub releases](https://github.com/spring-projects/spring-modulith/releases)

### Inferences
- Worth it when modules have their own persistence and event handling and the full-context test gets slow. For a small forum with few modules, one full `@SpringBootTest` suite plus `verify()` is likely enough. Opinion.
- The docs' Kotlin `@MockitoBean` snippet is not valid Kotlin as written. Use `@MockitoBean lateinit var x: Type` (noted by the fetch tool, not in the docs).

### Gaps
- No benchmark of speed gain for module tests was found.
- No Kotlin-specific problems with `@ApplicationModuleTest` (for example open classes under `kotlin-spring`) were found, but also not searched for specifically.

## Source reliability notes
- Primary: Maven Central metadata, Spring Modulith reference docs, GitHub releases, Spring blog, Kotlin docs, ArchUnit guide, Gradle docs.
- Conflict: web search summaries suggested the latest Modulith GA was 2.1.x with 2.2 still RC. Maven Central and GitHub releases show 2.2.0 released 2026-11-19. Maven Central was treated as authoritative.
- Search-tool summaries (not direct page reads) were used for: the startup verification property, the ProAndroidDev ArchUnit point, the Thoughtworks-adjacent erosion guidance, and `spring-modulith-module-archunit`. They are flagged above.
