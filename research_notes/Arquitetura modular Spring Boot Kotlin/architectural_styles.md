# Architectural styles for a Spring Boot + Kotlin backend (forum-like app, small team)

Research date: 2026-11-30. Ecosystem state verified from docs: Spring Boot reference at 4.2.0 (current), Spring Modulith reference at 2.2.0, Kotlin baseline 2.2 (Boot 4.0), Kotlin 2.4 planned for Framework 7.1 / Boot 4.2. Items from older material (Boot 2/3, pre-2020 blogs) are flagged "[OLD]". Opinion is flagged "[OPINION]".

## 1. What are the main styles and how is each laid out in Spring Boot + Kotlin?

### Takeaway
Six styles are really three axes: (a) how you slice the code (by technical layer vs by feature/component), (b) how you point dependencies (classic layered vs ports-and-adapters/clean), and (c) how strictly you enforce boundaries (convention vs Spring Modulith verification vs separate build modules/services). Simon Brown argues that package-by-layer vs hexagonal often look identical in code unless visibility is restricted. Spring's own Kotlin tutorial still uses a flat, role-grouped layout, while Spring Modulith's convention is "one top-level package per business module."

### Cited Findings
- **Classic layered / package-by-layer** groups types of the same kind (controller, service, repository, model). Spring's official Kotlin tutorial puts all code in one package (`com.example.blog`) with files grouped by role: `HttpControllers.kt`, `Entities.kt`, `Repositories.kt`, `Extensions.kt`, `BlogConfiguration.kt`, `BlogProperties.kt`. Tests mirror it. Note this is a tutorial-scale app, not a recommendation for larger ones — [Spring Boot Kotlin tutorial](https://spring.io/guides/tutorials/spring-boot-kotlin)
- In that tutorial, entities are `data class` with `val` properties, mapped with Spring Data JDBC (not JPA); the DTO mapping is a private extension function (`Article.toDto()`); the `kotlin-spring` (all-open) plugin is used, the no-arg plugin is not mentioned. The tutorial was moved from Spring Data JPA to Spring Data JDBC — [Spring Boot Kotlin tutorial](https://spring.io/guides/tutorials/spring-boot-kotlin); [Next level Kotlin support in Spring Boot 4](https://spring.io/blog/2025/12/18/next-level-kotlin-support-in-spring-boot-4/)
- Brown's critique of package-by-layer: when everything is `public`, "the packages are simply an organisation mechanism", and "a ports & adapters architecture is really just a layered architecture with some different naming". Package-by-feature/component lets you restrict access so callers cannot "go behind the service, directly to the DAO", and "the compiler can do some of this work for you" — [Simon Brown, Layers, hexagons, features and components](https://www.goodreads.com/author_blog_posts/14401770-layers-hexagons-features-and-components) (2015-era blog, mirror; [OLD] Java-centric but the principle is language-agnostic). Brown's "package by component" = package-by-feature but with the UI outside the component — same source.
- Brown's "Clean Architecture: The Missing Chapter" is said (secondary summary) to call both horizontal and vertical layering suboptimal and favour package-by-component. I could not read the chapter itself — [Milan Jovanovic summary](https://milanjovanovic.tech/blog/clean-architecture-the-missing-chapter.md) (secondary)
- **Package-by-feature / vertical slice / modular monolith (Spring Modulith convention):** "By default, each direct sub-package of the main package is considered an application module package." A simple module has no sub-packages (package-private types hidden, public types = API). An "advanced" module has sub-packages: the base package is the API, sub-packages like `internal` are internal — [Spring Modulith, Fundamentals (2.2.0)](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- Drotbohm's rationale: aligning code with the business domain "has proven to lead to better structured applications that are ultimately more understandable and maintainable"; and "in plain Java, packages are not hierarchical. A sub-package is not hidden inside a parent one", hence the convention that `internal` is private — [Introducing Spring Modulith (2022-10-21)](https://spring.io/blog/2022/10/21/introducing-spring-modulith)
- The Spring Modulith module definition: provided interface (beans + published application events), internal implementation, required interface (bean dependencies, listened-to events, config properties) — [Spring Modulith Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- Chris Richardson (microservices.io) makes the same case for organising by domain instead of layer: layered code forces teams to "work across the technical layers, which can be a source of friction that reduces productivity", and a change to a shared persistence class can force testing unrelated domains — [microservices.io, How modular can your monolith go? Part 1](https://microservices.io/post/architecture/2023/07/31/how-modular-can-your-monolith-go-part-1.html)
- **Hexagonal / ports-and-adapters** (Cockburn): the goal is to let the application "be driven by users, programs, automated tests" and be developed "in isolation from its eventual run-time devices and databases"; "Create your application to work without either a UI or a database". Ports = API of purposeful conversation; adapters convert to device-specific signals; primary (driving) vs secondary (driven) sides; "code pertaining to the inside part should not leak into the outside part" — [Alistair Cockburn, Hexagonal architecture](https://alistair.cockburn.us/hexagonal-architecture/) (original 2005 text, [OLD] but is the primary source)
- **Clean architecture** (Robert C. Martin, 2012): Dependency Rule — source dependencies point inward; Entities (enterprise rules) inside, Use Cases (application rules) around them — [The Clean Architecture, blog.cleancoder.com](https://blog.cleancoder.com/uncle-bob/2012/08/13/the-clean-architecture.html) (only excerpts/secondary summaries were readable: [InformIT](https://www.informit.com/articles/article.aspx?p=2832399)). [OLD] 2012.
- **DDD tactical patterns in Spring:** Spring Data treats repository-managed entities as aggregate roots; `@DomainEvents` / `@AfterDomainEventPublication` on an aggregate publish events whenever `save(…)`/`saveAll`/`delete(…)` is called with the instance; `deleteById` does not publish — [Spring Data Commons, Domain events](https://docs.spring.io/spring-data/commons/reference/repositories/core-domain-events.html)
- Spring Modulith optionally integrates jMolecules ArchUnit rules (DDD + architectural verification) when on the classpath — [Spring Modulith, Verification](https://docs.spring.io/spring-modulith/reference/verification.html)
- Typical layouts (synthesis, not a single source):
  - Layered: `controller/ service/ repository/ model/ dto/`.
  - Feature/Modulith: `forum/` main package with `post/`, `comment/`, `vote/`, `moderation/`, `profile/` each holding its API (service facade, DTOs, events) at the base and `internal/` for entities/repositories/controllers (the Modulith "advanced module" shape).
  - Hexagonal: per module `domain/`, `application/` (use cases + `port/in`, `port/out`), `adapter/in/web`, `adapter/out/persistence`.

### Inferences
- For a forum, the natural top-level split is by business capability (posts, comments, votes, moderation, profiles), with layering (if any) inside each capability. Pure package-by-layer gives no compiler- or tool-enforced boundary.
- Hexagonal/clean are dependency-direction rules that can be applied inside a feature module; they are not alternatives to package-by-feature (Brown's point that visibility, not naming, creates real encapsulation).
- [OPINION/synthesis] The ports/adapters vocabulary adds value mostly where there is a real external dependency to isolate (e.g., email, object storage, search), not for the JPA repository.

### Gaps
- No primary source fetched for Vaughn Vernon's "Implementing Domain-Driven Design" aggregate-design rules (small aggregates, reference by identity); claims about them would be from memory and are omitted.
- Herberto Graca's "Explicit Architecture" was not fetched.
- Brown's own text of "The Missing Chapter" was not read, only secondary summaries.

---

## 2. Spring / community guidance: modular monolith vs microservices, and the cost of over-engineering

### Takeaway
Spring's official position (Spring Modulith, now a first-class project at 2.2) is to build a domain-aligned, boundary-verified modular monolith; Fowler's "Monolith First" and Brown agree that a well-structured monolith is the prerequisite for microservices. Practitioner criticism of full hexagonal on small/CRUD-heavy code is consistent (mapper triplication, single-implementation interfaces, mock-heavy tests) but is mostly blog opinion, not measured evidence.

### Cited Findings
- Spring Modulith is "an opinionated toolkit to build domain-driven, modular applications with Spring Boot"; reference docs at version 2.2.0 — [Spring Modulith reference](https://docs.spring.io/spring-modulith/reference/index.html)
- Modulith 2.0 GA (2025-11-21) was the first release on Spring Boot 4 / Framework 7; 2.0 reworked the event publication registry (JDBC, JPA, MongoDB, Neo4j), replaced `@ApplicationEventListener` with `@ApplicationModuleListener`, and allows structural verification at startup (the latter claims via secondary source) — [Spring blog, Modulith 2.0 GA](https://spring.io/blog/2025/11/21/spring-modulith-2-0-ga-1-4-5-and-1-3-11-released/); [Java Code Geeks](https://www.javacodegeeks.com/?p=144240) (secondary). 2.1 moved to Boot 4.1; a 2.2 RC1 was listed for 2026-10-23 on the author page — [spring.io/authors/odrotbohm](https://spring.io/authors/odrotbohm). The reference docs at 2.2.0 imply 2.2 is now GA.
- `ApplicationModules.of(App).verify()` enforces: no cycles between modules (a DAG); references only to API packages, not another module's internal packages; optionally only explicitly allowed dependencies via `@ApplicationModule(allowedDependencies = …)`. `detectViolations()` allows filtering. Named interfaces (`@NamedInterface`) expose extra packages — [Verification](https://docs.spring.io/spring-modulith/reference/verification.html); [Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- Open modules (`Type.OPEN`) exist "primarily [for] code bases of existing projects gradually moving to the Spring Modulith recommended packaging structure" — [Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- Drotbohm recommends replacing direct cross-module bean dependencies with events, which is "often a better idea" than mocking other modules' beans — [Introducing Spring Modulith](https://spring.io/blog/2022/10/21/introducing-spring-modulith). The docs add: "If you find your application module depending on too many beans of other ones, that is usually a sign of high coupling… candidates for replacement by publishing domain events" — [Modulith testing](https://docs.spring.io/spring-modulith/reference/testing.html)
- Drotbohm's intro notes that monolithic modular systems "regained popularity", without weighing them against microservices; the Modulith docs do not themselves argue monolith vs microservices (I found no official Spring text that does) — [Introducing Spring Modulith](https://spring.io/blog/2022/10/21/introducing-spring-modulith); [Modulith index](https://docs.spring.io/spring-modulith/reference/index.html)
- Fowler, Monolith First (2015): "Almost all the successful microservice stories have started with a monolith that got too big and was broken up"; early on prioritise "speed (and thus cycle time for feedback)"; the MicroservicePremium is a drag; "Any refactoring of functionality between services is much harder than it is in a monolith"; advice: "design a monolith carefully, paying attention to modularity within the software"; the view is "by no means unanimous" — [Martin Fowler, MonolithFirst](https://www.martinfowler.com/bliki/MonolithFirst.html) ([OLD] 2015, still the canonical reference)
- Simon Brown's quip, as paraphrased by Fowler's site: if you can't build a well-structured monolith, why believe you can build well-structured microservices — [Fowler, Don't start with a monolith](https://www.martinfowler.com/articles/dont-start-monolith.html) (via search snippet; paraphrase, not a direct Brown source)
- Brown (2015): package-by-component echoes microservice principles: "a remotable service interface with a private implementation" — [Brown, Layers, hexagons, features and components](https://www.goodreads.com/author_blog_posts/14401770-layers-hexagons-features-and-components)
- Richardson: "The first rule of migrating to microservices is don't", and a monolith is not an anti-pattern — [microservices.io](https://microservices.io/post/architecture/2023/07/31/how-modular-can-your-monolith-go-part-1.html)
- **Over-engineering criticism (all [OPINION], blog-level):**
  - Victor Rentea lists: single-implementation interfaces ("Question any interface with a single implementation, in the same module"), strict layers producing delegating methods ("indirection without abstraction"), one-liner REST controllers ("Merge Controllers with Application Services, when developing a REST API"), mock-heavy tests, duplicate DTOs across REST/application/domain, a separate persistence model ("allow ORM on your Domain but learn it!"). For CRUD-like domains he says concentric architectures "might not be the best choice"; consider vertical slicing — [Victor Rentea](https://victorrentea.ro/blog/overengineering-in-onion-hexagonal-architectures/)
  - Mark Seemann deliberately skips use-case layers: extracting a use case from a controller added boilerplate without improving testability; cost "seems rather substantial" (C#, not Spring) — [ploeh.dk, Ports and fat adapters](https://blog.ploeh.dk/2025/04/01/ports-and-fat-adapters/)
  - Aggregated search results show a consistent practitioner view that hexagonal's cost (mappers, ports, extra modules) is hard to justify for small, short-lived CRUD apps and pays off for long-lived systems with real domain logic; BlaBlaCar describes a "pragmatic" variant skipping some interfaces — [BlaBlaCar](https://medium.com/blablacar/pragmatic-hexagonal-architecture-f0dbc70b736d); [ydarias](https://ydarias.github.io/hexagonal-architecture-too-much-boilerplate) (seen via search snippets only; not fetched)
  - Counter-view (from search snippets): for long-lived backends with real business logic the extra structure is cheaper than later coupling — [dev.to](https://dev.to/tacoda/hexagonal-architecture-should-be-your-default-4jdc) (opinion, not fetched).

### Inferences
- Official Spring direction = modular monolith with enforced module boundaries and event-based integration; microservices are not recommended as a starting point by any source found.
- The over-engineering evidence is anecdotal; no empirical study found.

### Gaps
- No Oliver Drotbohm text found that explicitly argues against microservices or against hexagonal; his InfoQ talk "Monoliths to modules" and his book were not read (only listed in search results).
- Brown's own "modular monoliths" talk/keynote slides were not read.
- JetBrains' Feb 2026 blog "Building modular monoliths with Kotlin and Spring" (blog.jetbrains.com/kotlin/2026/02/building-modular-monoliths-with-kotlin-and-spring/) is highly relevant but returned HTTP 403; only its existence and the search-snippet claim that it covers allowed dependencies in package-info are known. Worth reading manually.

---

## 3. Where business rules live and how testable they are

### Takeaway
Layered/feature styles with Spring Data JPA entities typically put rules in `@Service` classes (and optionally entity methods), tested with Spring context or mocks; hexagonal/clean/DDD push rules into framework-free domain objects that are unit-testable without Spring, at the price of mapping. Spring Modulith adds a middle tier: module-scoped integration tests.

### Cited Findings
- Hexagonal's declared testability goal: run the app headlessly with no UI or database, with test harness or mock DB as adapters — [Cockburn](https://alistair.cockburn.us/hexagonal-architecture/)
- Clean architecture: Entities hold enterprise-wide rules, independent of any application; use cases hold application-specific rules and orchestrate entities — [InformIT summary of Martin](https://www.informit.com/articles/article.aspx?p=2832399) (secondary)
- `@ApplicationModuleTest` "will run your integration test similar to what `@SpringBootTest` would have achieved but with the bootstrap actually limited to the application module"; bootstrap modes `STANDALONE` (default), `DIRECT_DEPENDENCIES`, `ALL_DEPENDENCIES`; efferent beans are best mocked; `Scenario` API tests event-driven flows; `@ModuleSlicing` combines with `@DataJpaTest`. API has Kotlin examples; no Kotlin-specific caveats documented — [Modulith testing](https://docs.spring.io/spring-modulith/reference/testing.html)
- Spring Boot's Kotlin guidance: JUnit 6 provided by default, MockK recommended for mocking Kotlin classes (SpringMockK offers `@MockkBean`/`@SpykBean`) — [Spring Boot Kotlin](https://docs.spring.io/spring-boot/reference/features/kotlin.html)
- Rentea: mocking every layer for trivial delegation makes test code several times the size of the code under test; test larger chunks (Honeycomb-style) — [Victor Rentea](https://victorrentea.ro/blog/overengineering-in-onion-hexagonal-architectures/) [OPINION]
- Seemann: the original controller was already testable through integration tests, so a use-case layer did not improve testability — [ploeh.dk](https://blog.ploeh.dk/2025/04/01/ports-and-fat-adapters/) [OPINION, C#]
- Drotbohm/Spring Data: aggregates can raise domain events (`@DomainEvents`) so state changes in one module notify others without direct calls; pairs naturally with rule-rich entities — [Spring Data events](https://docs.spring.io/spring-data/commons/reference/repositories/core-domain-events.html)

### Inferences
- Synthesis: Rules that benefit most from framework-free unit tests in a forum: vote rules (one vote per user per target, change/retract), comment-depth or lock rules, moderation state transitions (visible/hidden/removed), karma/score calculation, authorisation-by-role decisions. These can be plain Kotlin functions/classes in a feature module even without full hexagonal layering (a "functional core" inside a service/entity).
- Rich JPA entities (rules as methods) are unit-testable without Spring, since entities are plain classes; the pure-domain-model-plus-mapper approach is only needed for framework independence, which Rentea argues is poor value for ORM-backed apps.

### Gaps
- No quantitative data comparing test effort or defect rates by architecture style.

---

## 4. Kotlin-specific idioms that matter

### Takeaway
Kotlin favours a few flat, role-grouped files per package, extension functions for mapping, and `internal`/package scoping for encapsulation, but JPA entities need care (all-open/no-arg plugins; avoid default data-class equality). Boot 4 improves null-safety interop and keeps Kotlin 2.2 as a baseline.

### Cited Findings
- **Versions:** Spring Boot requires at least Kotlin 2.2.x; Boot docs at 4.2.0 — [Spring Boot Kotlin](https://docs.spring.io/spring-boot/reference/features/kotlin.html). Boot 4.0 / Framework 7.0 moved to a Kotlin 2.2 baseline; Boot 4.1 should leverage Kotlin 2.3; Framework 7.1 / Boot 4.2 should leverage Kotlin 2.4, all retaining the 2.2 baseline — [Spring blog, Next level Kotlin support in Spring Boot 4](https://spring.io/blog/2025/12/18/next-level-kotlin-support-in-spring-boot-4/) (plans stated Dec 2025; Boot docs now show 4.2.0, so Kotlin 2.4 usage is plausible but not verified)
- **Null-safety:** JSpecify annotations across the Spring portfolio now translate to Kotlin nullability (Kotlin 2.1+ enforces strict JSpecify handling); Spring/Reactor/Micrometer should no longer expose platform types — [Spring Boot Kotlin](https://docs.spring.io/spring-boot/reference/features/kotlin.html); [Spring blog](https://spring.io/blog/2025/12/18/next-level-kotlin-support-in-spring-boot-4/)
- **Plugins/flags:** `kotlin-spring` (all-open for Spring annotations, needed for proxies); recommended compiler flag `-Xannotation-default-target=param-property`; Jackson Kotlin module auto-registered. The Boot Kotlin page does not mention the JPA/no-arg plugin — [Spring Boot Kotlin](https://docs.spring.io/spring-boot/reference/features/kotlin.html) (the Kotlin docs' JPA page URL returned 404; the `kotlin-jpa` plugin claim is from the general ecosystem and not source-verified here)
- **Data classes:** Spring recommends immutable `val` data classes for `@ConfigurationProperties` (constructor binding); value classes' defaults don't work there — [Spring Boot Kotlin](https://docs.spring.io/spring-boot/reference/features/kotlin.html). In the Spring tutorial, entities are data classes under Spring Data JDBC — [tutorial](https://spring.io/guides/tutorials/spring-boot-kotlin).
- **Data classes as JPA entities — pitfalls:** all-property `equals`/`hashCode` breaks Set/Map membership when state changes or when IDs are generated on persist; `copy()` can create detached duplicates; Kotlin's final-by-default conflicts with proxying (plugins fix it). Common advice: regular class, or override equals/hashCode on identity/business key. Dissent: some say defaults are fine in many apps — [JetBrains IDEA blog, JPA and Kotlin pitfalls (Apr 2026)](https://blog.jetbrains.com/idea/2026/04/how-to-avoid-common-pitfalls-with-jpa-and-kotlin) (403 on fetch; findings from search-result summaries only); [DZone](https://dzone.com/articles/bets-practices-of-using-jpa-with-kotlin); [Baeldung](https://www.baeldung.com/kotlin-jpa); [dissent: levelup.gitconnected](https://levelup.gitconnected.com/spring-data-jpa-with-kotlin-entities-repositories-and-pitfalls-5804593a28f0)
- **Spring's own tutorial moved from Spring Data JPA to Spring Data JDBC** (design choice that avoids lazy proxy / equality complexity; aggregate-oriented) — [Spring blog](https://spring.io/blog/2025/12/18/next-level-kotlin-support-in-spring-boot-4/)
- **Extension functions for mapping:** Kotlin conventions: put extensions relevant to all clients next to the class; client-specific ones next to the client; "restrict the visibility of extension functions"; use private top-level extensions where needed; "Avoid creating files just to hold all extensions of some class" — [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html). The Spring tutorial's `private fun Article.toDto()` in the controller file follows this.
- **Multiple declarations per file:** allowed if semantically related and the file stays "not exceeding a few hundred lines"; multi-class files are named by content (e.g., `Entities.kt`), avoid `Util` — [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html)
- **Directory/package:** directories follow packages, common root omitted — same source.
- **Visibility:** conventions say omit redundant `public` unless writing a library; library authors should be explicit. Kotlin `internal` = module-wide (Gradle/Maven module), not package-wide; Kotlin has no package-private. (This definition is standard Kotlin knowledge; not fetched — treat as unsourced.) Brown's argument that real encapsulation needs restricted visibility applies, but Kotlin cannot do package-private, so Spring Modulith's package-convention verification (`internal` sub-package) fills the gap — [Modulith Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html) says "the Java compiler is not of much use to prevent these illegal references" when internal types must be public.
- **Sealed classes / sum types:** Seemann's example shows Visitor-based sum types are heavy in C#; Kotlin's `sealed` + `when` is the idiomatic equivalent (inference; not source-backed here).
- **Other Boot 4 Kotlin items:** `BeanRegistrarDsl`, coroutine context propagation, kotlinx-serialization starter — [Spring blog](https://spring.io/blog/2025/12/18/next-level-kotlin-support-in-spring-boot-4/)
- Modulith's Kotlin API usage is `ApplicationModules.of(Application::class.java).verify()`; package-level `@ApplicationModule` annotations in Java are done through `package-info.java`; how that is done in Kotlin (package-info only exists for Java) was not verified. A search snippet says the JetBrains tutorial defines allowed dependencies "in package-info" — [Verification](https://docs.spring.io/spring-modulith/reference/verification.html)

### Inferences
- A pragmatic Kotlin shape: per feature package, `Post.kt` (entity + small value types), `PostRepository.kt`, `PostService.kt`, `PostController.kt`, `PostDtos.kt` with mapping as extension functions near the controller or DTO; sealed interfaces for results/events in the module API.
- Prefer ordinary classes (or data classes with identity equality override) for JPA entities and data classes for DTOs/events/properties.
- Because Kotlin `internal` is Gradle-module-wide, it gives boundaries only if each feature is a separate Gradle module; within a single Gradle module use Modulith `internal` sub-packages + `verify()` (or ArchUnit).

### Gaps
- Kotlin docs JPA page 404; no primary source on `kotlin-jpa`/no-arg plugin behaviour or on `internal` + Modulith interplay (search found nothing).
- Kotlin 2.4-specific features relevant to this domain were not researched.
- Whether Hibernate 7 (Boot 4) changes entity guidance for Kotlin was not checked.

---

## 5. Sensible recommendation for a solo / small-team project wanting clear boundaries without heavy ceremony

### Takeaway
All sources converge on a domain-aligned modular monolith with enforced boundaries; the lightest enforcement for Spring is Spring Modulith (convention + `verify()` test), with layering and ports used only where complexity justifies. Anything beyond that (separate Gradle modules per feature, full ports/adapters with mappers, microservices) is justified only by evidence of need.

### Cited Findings
- Top-level package per business capability, `internal` sub-packages, `verify()` in a test, optional `allowedDependencies`, events for cross-module reactions — [Modulith Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html); [Verification](https://docs.spring.io/spring-modulith/reference/verification.html); [Introducing Modulith](https://spring.io/blog/2022/10/21/introducing-spring-modulith)
- Modulith supports gradual adoption via open modules — [Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- Fowler: speed of feedback first; design the monolith with attention to modularity; microservices only with "reasonable experience" — [MonolithFirst](https://www.martinfowler.com/bliki/MonolithFirst.html)
- Rentea's "start small" rule: weigh simplification against heterogeneity; merge controller and application service for REST; propagate REST DTOs inward unless several channels exist; keep ORM entities as domain; keep business rules in the domain not in services — [Victor Rentea](https://victorrentea.ro/blog/overengineering-in-onion-hexagonal-architectures/) [OPINION]
- Project-fit note: this repo's CLAUDE.md fixes the API as an OAuth2 resource server (Spring Boot + Kotlin) and the IdP as Keycloak, with user identity in tokens; module `profile` would therefore keep only forum-specific data keyed by the token subject (design implication, not a sourced claim).

### Inferences (synthesis/opinion, flagged)
- Suggested layout: `com.example.forum` main; modules `post`, `comment`, `vote`, `moderation`, `profile` (+ optional `shared`/`common` as an open or non-module package for security config and error handling). Each module: public facade/service + DTOs + events at base; `internal/` for entities, repositories, controllers (or controllers public if you prefer HTTP-first API; either is defensible).
- Cross-module: depend on IDs, not entities; moderation/votes react to events (`PostRemoved`, `VoteCast`) via `@ApplicationModuleListener` rather than calling each other's repositories; keep the dependency graph acyclic (e.g., `comment -> post`, `vote -> post/comment`, `moderation -> post/comment`) — acyclicity is enforced by `verify()`.
- Rules in rich entities/pure Kotlin functions inside each module; unit-test them without Spring; use `@ApplicationModuleTest`/`@DataJpaTest` for repository+service tests; one Testcontainers PostgreSQL if needed.
- Skip until pain appears: separate domain and JPA models, `port/adapter` interfaces for the repository, per-layer DTOs, multi-Gradle-module split, microservices.
- Introduce ports only for genuinely external collaborators (mail, storage, moderation/spam APIs) where a fake helps testing.
- Reconsider if: a feature module acquires complex invariants (moderation workflow), multiple entry points (REST + messaging), or a team grows beyond a handful.

### Gaps
- No empirical evidence on team-size thresholds; all thresholds above are opinion.
- Spring Modulith 2.x / Boot 4.2 specifics on Kotlin `package-info` equivalents and Gradle Kotlin setup should be confirmed in a spike.
- Version mismatch to confirm: Modulith 2.2.0 docs exist; the exact Boot version it targets (4.1 per milestones) should be checked in the compatibility matrix (appendix.html#compatibility-matrix, not fetched).
