# Cross-module references and communication in a modular monolith (Spring Boot + Kotlin)

Version context (verified via search/fetch, as of Nov 2026): Spring Modulith 2.0 GA (2025-11-21) was the first release baselined on Spring Boot 4 / Framework 7; reference docs show 2.2.0 as current stable (2.3.0-SNAPSHOT in progress). Modulith 1.x is Boot 3 era and is older material. I could not verify anything about Kotlin 2.4 specifically; the Modulith 2.0 release post does not mention Kotlin. Most blog sources below are Java or .NET; flagged where relevant. "FACT" = documented in a vendor/primary source; "OPINION" = an author's view.

## 1. Reference by identifier vs object/entity reference across modules

### Takeaway
Vernon's rule is to reference other aggregates by globally unique identity only. Spring Modulith forbids reaching into other modules' internal packages, so entities in internal packages cannot be referenced by other modules at all. The cost is that list queries needing data from the other aggregate/module cannot be a simple entity join. Vernon himself says to use a repository or domain service to look up dependents, and to consider theta joins or CQRS if query overhead hurts.

### Cited Findings
- FACT (Vernon, "Effective Aggregate Design", Part II): "Prefer references to external Aggregates only by their globally unique identity." Aggregates with inferred (id-only) references "are thus automatically smaller because references are never eagerly loaded"; "The model can perform better because instances require less time to load and take less memory." — [InformIT excerpt of the essay](https://www.informit.com/articles/article.aspx?p=2020371&seqNum=4)
- FACT: Vernon says identity references allow "almost-infinite scalability ... by continuous repartitioning of Aggregate data storage", and let distributed models form associations across Bounded Contexts — [InformIT](https://www.informit.com/articles/article.aspx?p=2020371&seqNum=4)
- FACT: Vernon concedes "Reference by identity doesn't completely prevent navigation through the model"; suggests "Use a Repository or Domain Service to look up dependent objects ahead of invoking the Aggregate behavior." He calls a repository used inside an aggregate "a form of lazy loading". — [InformIT](https://www.informit.com/articles/article.aspx?p=2020371&seqNum=4)
- FACT: Vernon admits identity-only references "could make it more difficult to serve clients that assemble and render" UI views, and "If query overhead causes performance issues, it may be worth considering the use of theta joins or CQRS." — [InformIT](https://www.informit.com/articles/article.aspx?p=2020371&seqNum=4)
- (Primary PDF at dddcommunity.org, [Vernon_2011_2.pdf](https://www.dddcommunity.org/wp-content/uploads/files/pdf_articles/Vernon_2011_2.pdf), could not be text-extracted by my fetch tool; the InformIT excerpt carries the same text. I did not read the book "Implementing Domain-Driven Design" chapter 10 directly.)
- FACT (Spring Modulith): a module's "required interface" is its references to other modules' Spring beans, application events listened to, and configuration properties. Sub-packages of the module base package (e.g. `order.internal`) are internal and "must not be referred to from other modules". — [Spring Modulith fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- FACT: Java visibility does not enforce this: "Java compiler is not of much use to prevent these illegal references" when an internal type is public; enforcement is by `ApplicationModules.verify()`. — [fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- FACT: `verify()` checks (1) no cycles ("dependencies between modules have to form a directed acyclic graph"), (2) access via API packages only, (3) optional `allowedDependencies`. It also auto-runs jMolecules ArchUnit DDD rules if jMolecules is on the classpath. — [Verification](https://docs.spring.io/spring-modulith/reference/verification.html)
- FACT: Modulith docs do not themselves state an "aggregates reference by id" rule (the verification and fundamentals pages I fetched do not cover aggregate/entity references).
- Third-party (Dec 2025, Java): uses jMolecules `Association<T, ID>` to hold only an ID in the aggregate, resolved explicitly via `AssociationResolver` (implemented by the repository). Stated trade-offs: aggregates stay decoupled and the resolver is mockable; cost is ceremony (inject resolver, call explicitly). Type-safe ID per aggregate gives compile-time safety. — [Jeremy Lem blog](https://jeremylem.github.io/blogging/2025/12/30/DDD_Spring_Modulith.html) (secondary; verify against jMolecules docs)

### Inferences
- In practice for this forum: `Post.authorId: UserId` (a Kotlin `@JvmInline value class` or plain UUID) rather than `@ManyToOne Profile`. JPA entities for `Profile` would live in the profile module's internal package, so a `@ManyToOne` from `posts` would fail `verify()` anyway.
- Value-class ids with JPA need care (Hibernate and `@JvmInline` interplay); I did not research this, treat as a gap to test.

### Gaps
- Did not read the book chapter itself, nor the jMolecules reference docs directly.
- No primary Spring source stating "use ids across modules"; this is a Vernon/DDD rule that Modulith's boundary enforcement makes de facto mandatory for entities.

## 2. Displaying data owned by another module (posts with author nicknames); N+1

### Takeaway
Sources converge on: never a hidden cross-module JOIN in application code; choose among (a) a public module API (batch lookup), (b) a read-only DB view as an explicit contract, (c) a local read model/copy fed by events, or (d) composition at API/UI level. A batch API (`findNicknames(ids)`) avoids N+1 while keeping coupling to a contract; copying is the most decoupled but eventually consistent and needs event infrastructure.

### Cited Findings
- OPINION (Kamil Grzybek, author of the Modular Monolith with DDD reference, as quoted in a GitHub discussion), ordered options: "Integrate modules by events"; "Execute 2 calls from GUI/API layer" and combine (Composite View); a separate reporting module fed by events or batch ETL; "direct call from one module to another as last resort"; "shared database as last, last, last, last, last resort". He opens with "There is no simple answer ... it depends on context and requirements." — [GitHub discussion #229](https://www.Github.com/kgrzybek/modular-monolith-with-ddd/discussions/229) (quoted by another participant, not first-hand)
- OPINION (Milan Jovanovic, .NET): cross-module communication "must go through the module's public API (or an asynchronous event)". Three options: public API (explicit coupling); dedicated read model that "owns a view model and subscribes to events", good "when modules might be extracted later"; read-only DB view with SELECT grants to a role. Caveat of view: "if you later split the database, the view will have to be replaced with a service call." — [Milan Jovanovic](https://milanjovanovic.tech/blog/how-to-keep-your-data-boundaries-intact-in-a-modular-monolith)
- OPINION (Derek Comartin, CodeOpinion): a join between Sales and Warehouse tables "couples ... at the database level" and "Your codebase can be lying to you"; hidden in queries it makes schema changes risky. Alternative: call an explicit API ("With the API, at least you have some means to migrate") or remodel so the consumer does not need the foreign data (Available-to-Promise). "There is no universal right answer here." and "if all the coupling is happening at the database level, what you still have is a big ball of mud." — [CodeOpinion](https://codeopinion.com/stop-joining-tables-in-your-modular-monolith/)
- OPINION (Lukasz Reszke): prefers duplicating data into local read models via integration events. Pros: no coupling, owner stays source of truth, consumer survives other module's outage, fast reads. Cons: eventual consistency, needs event infrastructure, duplicated storage. Rejects direct cross-schema querying ("coupling on the database level"). A commenter calls an event bus "overkill for most monoliths" and prefers a synchronous adapter at a single point. Reader raises the open question of how to get data at write time. — [DEV: Sharing data between modules](https://dev.to/lukaszreszke/sharing-data-between-modules-in-modular-monolith-50on)
- FACT (Fowler on CQRS): "different model to update information than the model you use to read"; "for most systems CQRS adds risky complexity"; suited to a minority of cases, applied to a single bounded context; "Many systems do fit a CRUD mental model". — [Fowler, CQRS](https://martinfowler.com/bliki/CQRS.html)
- FACT (Vernon): for query overhead, "theta joins or CQRS" are the escape hatches — [InformIT](https://www.informit.com/articles/article.aspx?p=2020371&seqNum=4)
- Coverage gap: no source found specifically recommending a batch-lookup module API; it is my inference as the common "API composition" variant (see Inferences). Microsoft/AWS modular-monolith guidance was not found (searches returned microservice material only).
- No Spring-specific documentation of N+1 across modules found; N+1 is a generic consequence of per-id lookup.

### Inferences
- Option comparison for "posts list with author nicknames":
  - Batch API: `profiles.nicknamesOf(Set<UserId>): Map<UserId, Nickname>`; one extra query per page (2 queries total, no N+1). Same transaction, fully consistent, trivial to implement. Coupling: posts depends on profile's public API (one-way). Weak point: the page query and the lookup are in different modules so you cannot sort/filter posts by nickname in SQL.
  - Read-only SQL view or cross-schema JOIN: one query, supports sort/search by nickname; coupling hidden in SQL, breaks on profile table changes; acceptable only if explicit, versioned (a view owned by the profile module) and tested.
  - Denormalize (store `authorNickname` in post, update on `NicknameChanged` event): fastest reads, no cross-module call at read time; eventual consistency, need backfill/idempotent listener, and for a forum nickname changes are rare, so cost is low. Also natural if nickname should be a snapshot.
  - Full read model (CQRS-lite, own table fed by events): worthwhile only if feeds need cross-module filtering/sorting; Fowler's warning applies.
- Recommended start for a small forum: batch module API now; keep the call behind one interface so it can later be swapped for denormalized column without changing callers.

### Gaps
- No benchmark data on cost of extra batch query vs join.
- Did not find Spring Data/Hibernate-specific documentation on avoiding N+1 across module boundaries.

## 3. Types exposed across the boundary; mapping in Kotlin

### Takeaway
Expose small immutable view/DTO types plus the service interface from the module's base package (or a `@NamedInterface` package); keep entities and repositories internal. For mapping, community opinion in Kotlin leans toward hand-written extension functions for small/medium mappings, with generators (MapStruct via kapt, Konvert, KSP mappers) only for large volumes. All Kotlin mapping sources are opinions, not benchmarks.

### Cited Findings
- FACT: Only the base package is exposed by default; additional packages may be exposed with `@NamedInterface("spi")` on `package-info`; `allowedDependencies = "order :: spi"` restricts to that interface; `"order :: *"` covers all named interfaces but not the base package; `"order :: **"` covers both. — [fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- FACT: `Type.OPEN` modules relax encapsulation, mainly for legacy code; docs say open modules in a fully modularized app "usually hint at sub-optimal modularization". — [fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- FACT: `@ApplicationModuleTest` runs one module in `STANDALONE` mode by default; docs recommend mocking beans from other modules with `@MockitoBean` rather than widening scope; needing many other-module beans "is usually a sign of high coupling", suggesting domain events instead. — [Modulith testing](https://docs.spring.io/spring-modulith/reference/testing.html) (docs examples use Java; the Boot 4 name `@MockitoBean` is shown)
- Third-party: events carry IDs and only data consumers need; events are exposed via a named interface so consumers depend only on the events package. — [Jeremy Lem](https://jeremylem.github.io/blogging/2025/12/30/DDD_Spring_Modulith.html)
- OPINION (Kotlin community, Slack/blogs): hand-written extension functions are idiomatic; mappers "add complexity and bugs to save a few lines of trivial code"; gematik tech blog argues MapStruct isn't idiomatic in Kotlin; MapStruct works via kapt but "feels very Java-ish" and does not use Kotlin-specific features. Counterpoints: extension functions are static (harder to test/inject context such as locale), so some prefer mapper beans; Konvert/KDataMapper/KConMapper are Kotlin-native generators. — [Kotlin Slack thread](https://slack-chats.kotlinlang.org/t/480152/is-there-any-best-practices-to-create-in-kotlin-mappers-betw), [gematik blog](https://code.gematik.de/tech/2023/01/11/no-builder-in-kotlin.html), [MapStruct Kotlin example](https://github.com/filiphr/mapstruct-examples/blob/main/mapstruct-kotlin), [Konvert wiki](https://github.com/mcarleio/konvert/wiki)
- Caveat: I did not verify MapStruct/kapt status under Kotlin 2.4 / K2 (kapt in K2 mode and KSP situation); treat as a gap.

### Inferences
- Why entities should not leak: (a) `verify()` rejects it for internal packages; (b) a leaked JPA entity exposes lazy associations and mutable state, and callers can mutate it outside the owner's invariants; (c) it fixes the owner's schema as the contract. Stated by Vernon indirectly (aggregate boundary) rather than in one citable sentence.
- Pattern: module `profile` base package exposes `interface ProfileApi` and `data class ProfileSummary(val userId, val nickname)`; entity `ProfileEntity` and repository in `profile.internal`; mapping `internal fun ProfileEntity.toSummary()` as a private extension is zero-dependency. Mapper libraries only pay off at many fields/types; here DTOs are 2-4 fields.
- Kotlin classes are final by default; Modulith/Spring proxying needs `kotlin-spring` (all-open) plugin for `@Transactional`/`@ApplicationModuleListener` beans (general Spring-Kotlin knowledge, not verified in this research).

### Gaps
- No quantified cost/benefit of mapper libs; only opinions. No Kotlin-specific Modulith docs found.

## 4. Event-driven communication

### Takeaway
Spring Modulith's `@ApplicationModuleListener` = `@Async` + `@Transactional(REQUIRES_NEW)` + `@TransactionalEventListener`, backed by an event publication registry (persisted in the same transaction as the business change) giving at-least-once delivery with resubmission. Synchronous listeners keep a single transaction and simple consistency, at the price of widening the transaction and coupling; async ones give eventual consistency and require idempotent listeners and failure handling.

### Cited Findings
- FACT: `@ApplicationModuleListener` "is equivalent to combining `@Async`, `@Transactional(propagation = REQUIRES_NEW)`, and `@TransactionalEventListener`". — [Modulith events (2.2.0)](https://docs.spring.io/spring-modulith/reference/events.html)
- FACT: By default event publication is synchronous, so the transactional semantics are unchanged: "a very simple consistency model (either both the status change ... and the inventory update succeed or none...) ... but also for the bad as more triggered related functionality will widen the transaction boundary". — [events](https://docs.spring.io/spring-modulith/reference/events.html)
- FACT: With async + `@TransactionalEventListener`, "if the listener fails for whatever reason, the event publication is lost, unless each listener implements its own safety net" which motivates the registry. — [events](https://docs.spring.io/spring-modulith/reference/events.html)
- FACT: Registry writes publication entries, one per transactional listener, "as part of the original business transaction"; on listener failure the entry stays so retries are possible; `spring.modulith.events.republish-outstanding-events-on-restart` re-publishes on restart. — [events](https://docs.spring.io/spring-modulith/reference/events.html)
- FACT (2.x): lifecycle states PUBLISHED, PROCESSING, COMPLETED, FAILED, RESUBMITTED (since 2.0) and ABANDONED (since 2.2); APIs `FailedEventPublications`, `IncompleteEventPublications` with `ResubmissionOptions` (batch size, min age, filter); `AbandonPolicy` and `spring.modulith.events.resubmission.abandon-after-attempts` (default -1, disabled); `spring.modulith.events.staleness` (default off). — [events](https://docs.spring.io/spring-modulith/reference/events.html)
- FACT: Completion modes `UPDATE` (default, keeps rows, needs purging), `DELETE`, `ARCHIVE` (since 1.3). Starters: JPA, JDBC, MongoDB, Neo4j. JDBC schema auto-creation backs off if tables already exist, e.g. created by Flyway/Liquibase (`spring.modulith.events.jdbc.schema-initialization.enabled`). — [events](https://docs.spring.io/spring-modulith/reference/events.html)
- FACT: Externalization (`@Externalized`) to Kafka/AMQP/JMS; since 2.1 outbox-mode via Namastack Outbox or JobRunr; docs state the native async-listener approach "lacks critical features developers might expect from actual outbox pattern implementations". — [events](https://docs.spring.io/spring-modulith/reference/events.html)
- FACT: Modulith 2.0 headline: "Overhaul event publication lifecycle" and Boot 4/Framework 7 baselines; deprecated `@ApplicationEventListener` removed. — [2.0 GA post](https://spring.io/blog/2025/11/21/spring-modulith-2-0-ga-1-4-5-and-1-3-11-released/)
- FACT: Test support `PublishedEvents`/`AssertablePublishedEvents` and `Scenario` API; scenario stimulus runs in a new transaction that is never rolled back, so clean up manually. — [events](https://docs.spring.io/spring-modulith/reference/events.html), [testing](https://docs.spring.io/spring-modulith/reference/testing.html)
- Third-party (Java): listener failure does not roll back the publisher; delivery is at-least-once so "listeners must be idempotent"; swallowing exceptions loses the event, rethrowing keeps it for retry; `BEFORE_COMMIT` sync listeners couple more tightly. — [Jeremy Lem](https://jeremylem.github.io/blogging/2025/12/30/DDD_Spring_Modulith.html)
- OPINION (Grzybek): events first for module integration — [GitHub #229](https://www.Github.com/kgrzybek/modular-monolith-with-ddd/discussions/229). OPINION (a commenter): event bus "overkill for most monoliths" — [DEV](https://dev.to/lukaszreszke/sharing-data-between-modules-in-modular-monolith-50on)

### Inferences
- Forum mapping:
  - Votes -> post/comment score: option A (sync, same transaction): voting module publishes `VoteCast`/`VoteChanged`; content module updates score in a plain `@EventListener`/`BEFORE_COMMIT` listener; score and vote atomically consistent, but vote writes are coupled to content update latency/locks (hot posts). Option B (`@ApplicationModuleListener`): eventually consistent score, listener must be idempotent (e.g. recompute score from vote count, or apply delta keyed by event id) and ordering is not guaranteed with async listeners, so recompute/upsert is safer than delta. Alternatively keep score in the voting module and expose via API (no event).
  - Moderation removes content/bans user: `ContentRemoved`, `UserBanned` events consumed by content/votes/auth; async at-least-once suits "cascade" effects but enforcement-critical checks (banned user can't post) should be checked synchronously via an API call or token claim rather than relying on eventual propagation.
- Events hide control flow: IDE navigation and reasoning get harder as listeners multiply; Modulith's Documenter/module canvases and the `Scenario` API partly mitigate. (Inference, no direct source.)

### Gaps
- No primary source on ordering guarantees of `@ApplicationModuleListener` under concurrency; none on Kotlin-specific listener caveats.
- No quantified comparison of registry performance; JPA vs JDBC starter choice not researched.

## 5. Direct synchronous calls and avoiding circular dependencies

### Takeaway
Synchronous calls to another module's public service within one transaction are allowed and simplest, but each shared transaction couples modules; cycles are forbidden by `verify()`. Break cycles by one-way dependency plus events for the reverse direction (or dependency inversion with an SPI interface owned by the consumer/lower module).

### Cited Findings
- FACT: Modulith forbids cycles between modules (DAG). — [Verification](https://docs.spring.io/spring-modulith/reference/verification.html)
- FACT: Docs present synchronous listener approach as keeping simple consistency but widening the transaction boundary; and suggest replacing numerous cross-module bean dependencies with events. — [events](https://docs.spring.io/spring-modulith/reference/events.html), [testing](https://docs.spring.io/spring-modulith/reference/testing.html)
- OPINION (Milan Jovanovic): shared transactions are an escape hatch; "Every shared transaction couples the modules a little more." — [schema vs database per module](https://milanjovanovic.tech/blog/schema-per-module-vs-database-per-module)
- OPINION (Grzybek): direct module-to-module call is a "last resort" after events and API-level composition. — [GitHub #229](https://www.Github.com/kgrzybek/modular-monolith-with-ddd/discussions/229)
- FACT: `@NamedInterface("spi")` plus `allowedDependencies` can express an SPI package that other modules implement/consume — [fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)
- Shared kernel as a cycle-breaker: no primary Spring source found; standard DDD concept (Evans) not re-verified here.

### Inferences
- Suggested dependency direction for the forum: `identity/profile` (lowest) <- `content (posts, comments)` <- `voting` and `moderation`. Votes need to change scores in content: either voting depends on content API (`content.adjustScore`) or content listens to voting's events; pick one direction. Moderation depends on content/profile APIs for removal/ban (one way); content/profile learn about moderation outcomes only via events (`ContentRemoved`, `UserBanned`) to avoid a cycle.
- Shared kernel (ids, value types such as `UserId`, `PostId`, `Page`) should stay tiny; it is the only place where all modules legitimately share code, and it is a coupling hotspot.
- Dependency inversion: if module A needs data from B and B needs A, define the interface in A's published package and let B implement it, or replace one direction with an event.

### Gaps
- No primary source quantifying when same-transaction sync calls become problematic; no Spring doc on module-level dependency inversion beyond `@NamedInterface`.

## 6. Database level: schema layout, foreign keys, Flyway ownership

### Takeaway
Sources favor schema-per-module (logical isolation, one database) with each module owning its migrations; database-per-module only when extraction/independent scaling is needed. Cross-module foreign keys: sources discuss them mostly by implication; no authoritative document says keep or drop, so this is a judgment call weighed against extractability.

### Cited Findings
- OPINION (Jovanovic): start schema-per-module for low overhead; schema isolation is only logical, shared transactions remain possible; database-per-module makes cross-module transactions "Impossible, forces saga and outbox patterns"; extraction from schema-per-module needs a data-migration step; enforce with per-module DB users so "a cross-module query fails with a permission error instead of succeeding unnoticed". Per-module migration history tables avoid coupling migration workflows (EF Core example, .NET). — [Schema-per-module vs database-per-module](https://milanjovanovic.tech/blog/schema-per-module-vs-database-per-module)
- Secondary report: Grzybek's reference app gives each module a separate schema with no shared data; another author says dropping FKs when extracting is not a problem. I could not confirm Grzybek's own wording on cross-module FKs. — [Full Scale article via search](https://fullscale.io/blog/modular-monolith-vs-microservices/) (unverified secondary)
- FACT: Spring Boot's Flyway default location is `classpath:db/migration`; `spring.flyway.locations` accepts a comma-separated list; `spring.flyway.schemas` can list several schemas. Boot auto-config handles a single Flyway bean; separate runs per module need manual `Flyway` beans. — [Spring Boot data initialization](https://docs.spring.io/spring-boot/how-to/data-initialization.html), [Baeldung (usage detail)](https://www.baeldung.com/spring-boot-flyway-multiple-databases), [Redgate on multiple schemas](https://www.red-gate.com/blog/handling-multiple-schemas-in-the-same-database-with-flyway/) (snippet-level from search; not opened in full)
- FACT: Modulith JDBC event publication table creation backs off if the table already exists (so can be created by your own Flyway migration). — [events](https://docs.spring.io/spring-modulith/reference/events.html)
- OPINION (Jovanovic): read-only views with SELECT grants can serve as a controlled cross-schema contract. — [Milan Jovanovic](https://milanjovanovic.tech/blog/how-to-keep-your-data-boundaries-intact-in-a-modular-monolith)

### Inferences
- Likely pragmatic setup: one Postgres database, one schema per module (`profile`, `content`, `voting`, `moderation`, plus `event_publication` in a shared/infra schema or the default), one Flyway run with `locations=classpath:db/migration/<module>` per module or per-module Flyway beans with `schemas=<module>` and separate `flyway_schema_history` tables. A single Flyway run orders versions globally across locations (my understanding of Flyway; not verified in this research), so per-module versioning needs either a per-module Flyway instance or a version-prefix convention.
- FKs: intra-module FKs: keep. Cross-module FKs (e.g. `post.author_id -> profile.id`): trade-off between integrity (cannot delete a profile with posts; DB prevents dangling ids) and coupling (blocks extracting a module, forces ordering of migrations/deletes, creates hidden dependency invisible to `verify()`). Forum-specific nuance: user bans/removals are soft states, so dangling ids are unlikely, favoring keeping integrity only if you accept the coupling; otherwise drop and rely on application-level validation. This is a judgment, not a documented rule.
- Per-module DB roles/permissions are the only way to make a schema-per-module rule enforceable at DB level, since Modulith's `verify()` checks only Java code and cannot see SQL.

### Gaps
- No primary source on Flyway handling of per-module migrations in a single database with Modulith; no Modulith documentation on database schema layout. Microsoft/AWS modular-monolith guidance not found.
- Kamil Grzybek's own statement on cross-module FKs not retrieved.
