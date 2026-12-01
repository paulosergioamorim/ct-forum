# Modelling entity relationships and aggregates in Spring Boot + Kotlin (JPA/Hibernate vs Spring Data JDBC)

Research date: 2026-11-30. Items marked [FACT] are documented in a primary source; [OPINION] are author recommendations; [UNVERIFIED] come from background knowledge and had no fetched source.

## 1. Aggregates and JPA relationships (associations, fetch, cascade, N+1)

### Takeaway
DDD aggregate rules (one root, one consistency boundary, cross-aggregate links by id) are stated explicitly by Spring Data JDBC docs; JPA does not enforce them, so you must apply them by discipline (ids instead of `@ManyToOne` across aggregates, small `@OneToMany`). For JPA, Vlad Mihalcea's advice: bidirectional `@OneToMany` with helper methods, LAZY everywhere, `Set` for `@ManyToMany`, no REMOVE cascade there, and fetch at most one collection per query.

### Cited Findings
- [FACT] "An aggregate is a group of entities that is guaranteed to be consistent between atomic changes to it"; one root per aggregate; manipulated only via root methods; one Repository per aggregate root; everything reachable from the root is part of it. — [Spring Data JDBC, DDD page](https://docs.spring.io/spring-data/relational/reference/jdbc/domain-driven-design.html)
- [FACT] "References across aggregates are not guaranteed to be consistent at all times. They are guaranteed to become consistent eventually." — [same](https://docs.spring.io/spring-data/relational/reference/jdbc/domain-driven-design.html)
- [FACT/OPINION] Spring team blog: "any Many-to-One and Many-to-Many relationship must be modeled by just referencing the id"; navigate the inverse direction with a repository query; avoid bidirectional dependencies between aggregates; a shared entity can be part of exactly one aggregate. (Article does not cite Vernon's rules by name.) — [Spring blog, References and Aggregates (2018)](https://spring.io/blog/2018/09/24/spring-data-jdbc-references-and-aggregates)
- [OPINION] Vlad Mihalcea: "Bidirectional @OneToMany associations are way better than unidirectional ones." Plain unidirectional `@OneToMany` creates a join table; with `@JoinColumn` it removes the table but still emits extra UPDATEs. — [Mihalcea, OneToMany](https://vladmihalcea.com/the-best-way-to-map-a-onetomany-association-with-jpa-and-hibernate/)
- [OPINION] Same article: always provide `addX`/`removeX` helpers on the parent for bidirectional associations; `mappedBy` on the parent, child owns the FK; use `FetchType.LAZY` on `@ManyToOne`; examples use `cascade = ALL` + `orphanRemoval = true`; "@OneToMany is practical only when many means few" (for large child sets query with pagination from the child side). — [same](https://vladmihalcea.com/the-best-way-to-map-a-onetomany-association-with-jpa-and-hibernate/)
- [OPINION] `@ManyToMany`: "always use a java.util.Set and avoid the java.util.List" (List removal deletes all join rows and reinserts); cascade only PERSIST/MERGE, never REMOVE. — [Mihalcea, ManyToMany](https://vladmihalcea.com/the-best-way-to-use-the-manytomany-annotation-with-jpa-and-hibernate/)
- [FACT/OPINION] N+1: `@ManyToOne`/`@OneToOne` default to EAGER; EAGER is "a bad idea"; JPQL/Criteria without `JOIN FETCH` do not add a join; fix with `JOIN FETCH` or a joined projection selecting only needed columns; lazy access in a loop also causes N+1. — [Mihalcea, N+1](https://vladmihalcea.com/n-plus-1-query-problem/)
- [OPINION] `MultipleBagFetchException` appears when join-fetching two `List` bags; switching to `Set` only gives a Cartesian product (his example: 50 posts x 20 comments x 10 tags = 10,000 rows) and is "the wrong fix"; best practice is "load at most one collection at a time" (follow-up query `where p in :posts`), or MULTISET via jOOQ/Blaze-Persistence. — [Mihalcea, MultipleBagFetchException](https://vladmihalcea.com/hibernate-multiplebagfetchexception/)
- [FACT] Hibernate 7.0 removed/changed relevant mapping bits: `@Where` -> `@SQLRestriction`; `@Proxy`, `@LazyCollection`, `@LazyToOne` removed; cascade PERSIST no longer auto-enabled on `@Id`/`@MapsId` associations; ambiguous combined mappings (e.g. `@Basic` + `@ManyToOne`) now error; persisting an entity whose cascade hits a detached instance throws `EntityExistsException`. — [Hibernate 7.0 migration guide](https://docs.hibernate.org/orm/7.0/migration-guide/)
- [FACT] Hibernate 7.0 requires Java 17; Jakarta Persistence 3.2 changes type parameters in Criteria/Graph APIs. — [Hibernate 7.0 migration guide](https://docs.hibernate.org/orm/7.0/migration-guide/)
- [FACT] Hibernate user guide TOC lists batch fetching (§12.8, `hibernate.default_batch_fetch_size`), JPA entity graphs (§12.6), fetch profiles (§12.7) as the dynamic-fetching tools (text itself not retrieved). — [Hibernate 7.1 user guide](https://docs.hibernate.org/orm/7.1/userguide/html_single/Hibernate_User_Guide.html)

### Inferences
- Applied to a forum: Post -> Comment tree and Vote should be separate aggregates referencing each other and the user by id (UUID/Long), not by `@ManyToOne` object graphs; a `Post` with `@OneToMany comments` would violate "many means few".
- Use `@ManyToOne(fetch = LAZY)` for any intra-aggregate parent link, avoid EAGER, and list endpoints should use DTO projections or join fetch of a single association.

### Gaps
- No fetched source for `@BatchSize`/entity-graph semantics, or for the HHH000104 "in-memory pagination with join fetch" warning (the Mihalcea N+1 and bag articles do not cover it); Thorben Janssen page returned 404.
- No source on orphanRemoval pitfalls beyond the example usage.

## 2. Kotlin + JPA specifics (plugins, data classes, equals/hashCode, ids, lateinit, Boot 4 / Hibernate 7)

### Takeaway
Use the `kotlin-jpa` (no-arg + all-open for `@Entity`/`@Embeddable`/`@MappedSuperclass`) and `kotlin-spring` plugins; entities are regular classes with `var` mapped properties, nullable `var id: Long? = null` for generated keys, and id+type-based equals/hashCode. Official Kotlin docs say reserve data classes for DTOs.

### Cited Findings
- [FACT] JPA needs a zero-arg constructor and non-final classes (proxies for lazy loading); `kotlin-jpa` wraps `no-arg` + `all-open`; it recognises `@Entity`, `@Embeddable`, `@MappedSuperclass` in both `javax` and `jakarta`. Generated constructor is `@Deprecated(HIDDEN)` (callable by reflection/Java, not Kotlin). Gradle: `kotlin("plugin.jpa") version "2.4.21"`. Since Kotlin 2.3.20 `kotlin-maven-noarg` implicitly includes all-open. — [Kotlin docs, kotlin-jpa plugin](https://kotlinlang.org/docs/kotlin-jpa-plugin.html)
- [FACT] Official best practices: "Use a regular class, not a data class" (data classes derive equals/hashCode/toString from all properties, "breaks proxies" and can trigger lazy loading; "reserve data classes for DTOs and query results"); declare mapped properties as `var`; generated ids nullable and mutable (`var id: Long? = null`); `lateinit` not usable on primitives; "Base equals() and hashCode() only on the identifier and type, not on all properties". — [Kotlin docs, kotlin-jpa plugin](https://kotlinlang.org/docs/kotlin-jpa-plugin.html)
- [FACT] `kotlin-jpa` is defined to cover only the three JPA annotations; other types need a custom annotation registered in both `noArg` and `allOpen`. `noArg { invokeInitializers }` is off by default (so property initializers like `= mutableListOf()` do not run in the generated constructor unless enabled; the page does not elaborate consequences). — [Kotlin no-arg docs](https://kotlinlang.org/docs/no-arg-plugin.html), [kotlin-jpa](https://kotlinlang.org/docs/kotlin-jpa-plugin.html)
- [FACT] `kotlin-spring` is all-open preset for Spring-annotated classes (`@Component`, `@Transactional`, `@Configuration`...), not entities. — [Kotlin all-open docs](https://kotlinlang.org/docs/all-open-plugin.html), [kotlin-jpa page](https://kotlinlang.org/docs/kotlin-jpa-plugin.html)
- [OPINION/secondary] JetBrains blog (Jan/Apr 2026) says `val` compiles to final field while Jakarta Persistence expects non-final persistent fields, though many projects use `val` without visible bugs (only seen via search snippet; page itself returned 403). — [JetBrains blog](https://blog.jetbrains.com/idea/2026/01/how-to-avoid-common-pitfalls-with-jpa-and-kotlin)
- [OPINION] Mihalcea equals/hashCode for generated ids: `equals` true only if `id != null && id == other.id` (with `instanceof` check), `hashCode` = constant per class (`getClass().hashCode()`), so hash is stable across transient -> persistent transition. For natural ids or database-agnostic UUIDs assigned at construction, use them directly in equals/hashCode: "Both natural identifiers and database-agnostic UUIDs have the luxury of being known when the entity gets persisted." `toString` should use only basic attributes loaded with the entity. — [Mihalcea, equals/hashCode](https://vladmihalcea.com/the-best-way-to-implement-equals-hashcode-and-tostring-with-jpa-and-hibernate/)
- [FACT] Spring's official Kotlin tutorial uses Spring Data JDBC with immutable data classes and `@Id val id: Long? = null`, `AggregateReference`; it does not teach JPA. Spring Data JDBC treats a null/0 `@Version` (or null id) as new, which "works rather nicely" with ids generated at construction such as UUIDs. — [Spring Boot Kotlin tutorial](https://spring.io/guides/tutorials/spring-boot-kotlin), [Spring Data JDBC persistence](https://docs.spring.io/spring-data/relational/reference/jdbc/entity-persistence.html)
- [FACT] Spring Boot 4.0: baseline Kotlin 2.2 (current Kotlin docs show 2.4.21), Jakarta EE 11, Jackson 3 default (`tools.jackson`), modular starters (`spring-boot-starter-data-jpa`, `spring-boot-starter-data-jdbc`), `@EntityScan` moved to `org.springframework.boot.persistence.autoconfigure`, `hibernate-jpamodelgen` replaced by `hibernate-processor`. — [Boot 4.0 Migration Guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)
- [FACT] Spring Data JPA 4.0 (Spring Data 2025.1) raises baseline to JPA 3.2, i.e. Hibernate 7.1 (per the wiki release notes as summarized by search). — [Spring Data 2025.1 release notes](https://github.com/spring-projects/spring-data-commons/wiki/Spring-Data-2025.1-Release-Notes)
- [FACT] Hibernate 7.1: bidirectional association management in bytecode enhancement deprecated (manage both sides yourself); Maven enhancement `enableLazyInitialization`/`enableDirtyTracking` default true from 7.1.5. — [Hibernate 7.1 migration guide](https://docs.hibernate.org/orm/7.1/migration-guide/)
- Hibernate docs list versions 7.2, 7.3, 7.4 and 8.0 (implements JPA 4 milestone) as existing — [Hibernate migration guide index](https://docs.hibernate.org/orm/8.0/migration-guide/); a Hibernate maintainer says "8.0.0.Alpha1 ... implements this first JPA 4 milestone" — [Hibernate forum](https://discourse.hibernate.org/t/spring-boot-4-kotlin-app-using-hibernate-preparing-for-jpa-4/12148)

### Inferences
- With assigned UUIDs (id generated in the constructor), the id is non-null from construction, so `val id: UUID` is possible, but with Spring Data JPA `save()` an assigned id makes `isNew` false unless `@Version` (nullable wrapper) or `Persistable` is used -> extra SELECT/merge ([UNVERIFIED]: standard Spring Data JPA behaviour, not fetched).
- Collections: `private val _items: MutableSet<X> = mutableSetOf()` initializers run in normal constructors; given the no-arg default (`invokeInitializers=false`) Hibernate populates fields reflectively, so initializer values may be absent on hydration; Hibernate replaces collection fields anyway ([UNVERIFIED] on details).

### Gaps
- No primary source on `lateinit` for associations/collections, nor on `val` vs `var` for collections under Hibernate 7.
- No confirmation of the exact Hibernate patch level shipped with Boot 4.0.x/4.1 (search says 7.1/7.2).
- JPA 4 / records-as-entities not verified.
- Hibernate 7.0 migration guide did not mention UUID id generation or `@GenericGenerator` (a Mihalcea article on replacing the deprecated `@GenericGenerator` exists: https://vladmihalcea.com/replace-deprecated-genericgenerator/ - title only, not read).

## 3. Separate persistence entities vs domain model; anemic vs rich

### Takeaway
No fetched source recommends a mandatory split. The Spring-ecosystem direction (Drotbohm, jMolecules) is to keep one expressive model and derive persistence mapping from it; Fowler argues anemic models are an anti-pattern. A separate model is a cost trade-off, not documented best practice.

### Cited Findings
- [OPINION] Fowler: anemic domain models "incur all of the costs of a domain model, without yielding any of the benefits"; service layer is fine if thin; "Domain Models aren't always the best tool". — [Fowler, AnemicDomainModel](https://martinfowler.com/bliki/AnemicDomainModel.html)
- [OPINION] Drotbohm: the JPA entity is the coarsest concept with no notion of aggregates, so model semantics stay implicit; jMolecules expresses DDD building blocks (aggregate roots, identifiers) and its integrations generate JPA/Spring mappings, with ArchUnit rules verifying aggregate structure. — [Drotbohm, DDD building blocks](https://odrotbohm.github.io/2020/03/Implementing-DDD-Building-Blocks-in-Java), [jMolecules](https://odrotbohm.github.io/2021/02/Architecturally-evident-code-with-jMolecules), [jmolecules-integrations](https://www.github.com/xmolecules/jmolecules-integrations)
- [FACT] Kotlin docs say data classes are for DTOs/query results and entities should be regular classes — implies a mapping boundary between entity and DTO. — [kotlin-jpa](https://kotlinlang.org/docs/kotlin-jpa-plugin.html)

### Inferences
- Pragmatic stance: rich entity (behavior methods, private setters via `protected set`/encapsulated collections) as domain object, DTOs/view types separate; full domain-vs-persistence split only if the persistence model must diverge (e.g. Spring Data JDBC/immutable domain, or JPA quirks leaking). Spring Data JDBC reduces the need for a split because its entities can be plain immutable Kotlin data classes.

### Gaps
- No source arguing for a fully separate persistence model (e.g. hexagonal-architecture proponents, Thorben/Vlad/Baeldung) was fetched; no source found on mapper tooling (MapStruct vs hand-written extension functions) in Kotlin.

## 4. Spring Data JDBC, jOOQ, Exposed

### Takeaway
Spring Data JDBC is explicitly aggregate-oriented: no lazy loading, caching or dirty tracking; aggregates loaded and saved whole; cross-aggregate links via ids/`AggregateReference`. It fits small-aggregate, modular designs and idiomatic immutable Kotlin; trade-off is delete-and-reinsert of children on update and no many-to-one.

### Cited Findings
- [FACT] "SQL statements are issued when and only when you invoke a repository method"; fully loaded before return; lazy loading rejected so it is "always very obvious in the source code where the database might get accessed". No caching, no dirty tracking, no persistence context. — [Why Spring Data JDBC?](https://docs.spring.io/spring-data/relational/reference/jdbc/why.html), [Introducing Spring Data JDBC](https://spring.io/blog/2018/09/17/introducing-spring-data-jdbc)
- [FACT] `AggregateReference` "is a wrapper around an id value which marks that value as a reference to a different aggregate", with the type encoded; references inside an aggregate are 1-1 or 1-n, "not n-1 or n-m". — [Spring Data JDBC mapping](https://docs.spring.io/spring-data/relational/reference/jdbc/mapping.html)
- [FACT] `@MappedCollection(idColumn, keyColumn)`: `Set` (dedup), `Collection` (no dedup), `List` (stored as map with `_KEY` index column), `Map`. `@Embedded(onEmpty)` with prefix for value objects. Records and immutable classes are supported via constructor. — [mapping page](https://docs.spring.io/spring-data/relational/reference/jdbc/mapping.html)
- [FACT] Save semantics: new aggregate -> insert root then children; existing -> delete all referenced entities, update root, re-insert them ("It does not know the previous state of an aggregate"); "entities referenced from an aggregate root are deleted and recreated". `@Version` on the root for optimistic locking; `upsert` available on PostgreSQL etc. Single Query Loading is experimental. Only the aggregate may have FKs to non-root entities. — [entity persistence](https://docs.spring.io/spring-data/relational/reference/jdbc/entity-persistence.html), [DDD page](https://docs.spring.io/spring-data/relational/reference/jdbc/domain-driven-design.html)
- [FACT] Spring's own Kotlin tutorial picks Spring Data JDBC with immutable data classes and `AggregateReference`. — [tutorial](https://spring.io/guides/tutorials/spring-boot-kotlin)
- [OPINION] One guide: if modelled right the aggregate is small enough to fetch whole without performance problems (secondary summary). — via [search summary, Thorben Janssen](https://thorben-janssen.com/spring-data-jdbc-getting-started/)

### Inferences
- A forum Post aggregate must not own its Comments (unbounded) nor Votes: each is its own aggregate with `AggregateReference<Post, UUID>`; with JDBC, a Comment with thousands of siblings never gets "delete and reinsert".
- Delete-and-recreate means a root with a large child collection is costly on every save; keep children bounded.

### Gaps
- jOOQ and Exposed were not researched (no fetch); no sources on their Kotlin support, DSL/DAO pros/cons or Spring Boot 4 integration. Recommend a separate pass if needed.
- Spring Data JDBC 4.x-specific changes not verified.

## 5. Comment tree and votes

### Takeaway
For a comment tree, adjacency list (`parent_id`) alone is simplest and write-cheap, but whole-thread reads need recursive CTEs; ltree/materialized path makes subtree and ordering queries fast but moves are expensive. Votes: unique constraint on (user, target) + atomic SQL counter updates in the same transaction.

### Cited Findings
- [FACT] PostgreSQL `ltree`: trusted extension; label chars `A-Za-z0-9_-` (locale dependent), max 1000 chars per label, max 65535 labels per path; operators `@>`/`<@` (ancestor/descendant), `~` lquery, `nlevel`, `subpath`, `lca`; indexes: B-tree, hash, GiST (`gist_ltree_ops`, `siglen` up to 2024). Example `path <@ 'Top.Science'`. — [PostgreSQL ltree docs](https://www.postgresql.org/docs/current/ltree.html)
- [OPINION/secondary] Practitioner comparisons: adjacency list is cheapest to write and keeps referential integrity but needs recursive CTEs; materialized path/ltree gives cheap descendant queries but moving a subtree rewrites all descendant paths; closure table gives high read performance at extra write/storage cost (each insert adds a row per ancestor). One 2013 PostgreSQL mailing-list benchmark found recursive CTE ordering by path far slower (150 s vs 31 ms) - dated, setup-specific. Django treebeard rates materialized path as most compatible and ltree as experimental. — [treebeard](https://django-treebeard.readthedocs.io/en/stable/choosing.html), [libtree](https://libtree.readthedocs.io/en/latest/db_model.html), [pgsql mailing list](https://www.postgresql.org/message-id/527968A0.6070106@commontongue.com), [dev.to comparison](https://dev.to/dowerdev/implementing-hierarchical-data-structures-in-postgresql-ltree-vs-adjacency-list-vs-closure-table-2jpb)
- [OPINION/secondary] Votes: enforce one vote per user with a UNIQUE constraint and catch the violation (SELECT-then-INSERT races); increment counters in SQL (`SET count = count + 1`), not read-modify-write; use `INSERT ... ON CONFLICT`; update counter in the same transaction; consider periodic recount since the counter can drift. Sources are blog-quality, not Postgres docs. — [techinterview.org](https://www.techinterview.org/post/3233468394/lld-poll-system/), [oneuptime](https://oneuptime.com/blog/post/2026-01-25-postgresql-race-conditions/view)

### Inferences
- Comments in a forum are append-mostly (moves rare, deletion usually soft), which favours ltree/materialized path (or adjacency list + `depth` + root-id and a recursive CTE with LIMIT) over closure table; ltree is not natively mapped by Hibernate/Spring Data JDBC, so it would be a custom type or native queries/jOOQ. JPA/JDBC support for ltree not verified.
- Denormalised `score` on post/comment: accept eventual drift, update atomically via `UPDATE ... SET score = score + :delta`, optionally recompute by job; a JPA read-modify-write on the entity would need `@Version` or pessimistic lock.

### Gaps
- No primary-source (Postgres docs) fetch on recursive CTEs, `INSERT ... ON CONFLICT`, or isolation levels; no source on Reddit-style hot ranking or counter sharding; no reputable Kotlin/JPA mapping example of ltree found.

## 6. Layers: DTOs, view types, entities, mapping in Kotlin

### Takeaway
Kotlin docs: entities regular classes, data classes for DTOs and query results. No primary source prescribing mapper libraries was retrieved.

### Cited Findings
- [FACT] "reserve data classes for DTOs and query results" — [kotlin-jpa](https://kotlinlang.org/docs/kotlin-jpa-plugin.html)
- [OPINION] Joined/projection queries selecting only needed columns avoid N+1 and over-fetching on read endpoints — [Mihalcea N+1](https://vladmihalcea.com/n-plus-1-query-problem/); MULTISET/jOOQ or Blaze-Persistence for multi-collection reads — [Mihalcea](https://vladmihalcea.com/hibernate-multiplebagfetchexception/)
- [FACT] Boot 4 uses Jackson 3 (`tools.jackson`), relevant to DTO serialization annotations (`jackson-annotations` keeps old package). — [Boot 4 migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)

### Inferences
- Suggested layering: controller -> request/response DTOs (data classes) -> application service -> aggregate/entity (never exposed in API) -> repository; read side can bypass aggregates with query projections (Spring Data interface/class projections or jOOQ).

### Gaps
- No sourced guidance on MapStruct vs Kotlin extension functions (`fun Entity.toDto()`), nor on Spring Data projections docs; not fetched.
