# Review: module-contracts

Range reviewed: `35efa50..e2c9afa`. The uncommitted changes are the `Review:` line of `plan.md` and `.claude/settings.json` (not part of the work).

## Verdict

**Changes requested.** The reorganisation is done and I found no behaviour change, but the guard the request asked for ("testes de arquitetura para garantir as invariantes") has real holes (1 to 3), and some roots and contracts still hold things that are not shared (4, 5).

## How it was checked

- `./gradlew build --rerun-tasks` in `packages/api`: successful, 490 tests, 0 failures, 0 skipped, ktlint included. This rewrote the ignored `build/` directory.
- `openapi.json` has no diff against `35efa50`. The `EventContractTest` samples were not edited.
- Lines of `src/main` compared between base and HEAD (annotations, string literals, code lines): only moves, injection in place of `object` calls, and the changes the plan names.
- Mutations ran on a throwaway copy (`git archive HEAD` into the session scratchpad). No code in the repository was changed.
- No screen and no captures in this feature. The running app and its data were not touched. Database checks used Testcontainers only.

## Problems

### 1. The root rule lets logic into a root (criterion 2; request: invariants)

All of the following were added together to the throwaway copy, and `ContractArchitectureTest` passed (`BUILD SUCCESSFUL`):

| Added | Why it should matter |
| --- | --- |
| `fun mutStaffRule(a: Int)` appended to `shared/Staff.kt` | top-level function outside the exception list; criterion 2 says it SHALL fail |
| `fun mutAppRule(a: Int)` appended to `ForumApiApplication.kt` | same |
| `data object MutDataObject { fun allows(a: Int) = a > 0 }` in `profile` | criterion 2 says an `object` in a root SHALL fail |
| `sealed class MutSealed { fun rule(a: Int) = a * 2 }` | door 1 allows sealed types *of data* |
| `interface MutDefault { fun rule(a: Int): Int = a * 2 }` | implementation inside a contract |
| `data class MutDataClass(val a: Int) { fun rule() = a * 2 }` | logic in a root (door 1 allows `data class`, so this one is arguable) |
| `data class` whose companion holds `val rule: (Int) -> Int = { it * 2 }` | the companion check looks at declared functions only |

Causes, in `ContractArchitectureTest.kt`:
- `EXCEPTIONS` excludes the whole file facades `StaffKt`, `JwtSubjectKt` and `ForumApiApplicationKt`, not the named members `isStaff`, `subjectId` and `main`.
- `isData` accepts anything `isData || isSealed`, so a `data object` or a concrete-bodied sealed class passes whatever it declares.

The fixtures have no case for any of these. A plain `@Service` class, a plain `object` and a companion with a function placed in `profile` were reported by name, as expected.

### 2. No test would fail if the slice isolation rule were wrong (criteria 7 and 8)

I changed `foreignInternalAccess` to compare modules instead of units, so that `content`, `content.post` and `content.comment` count as one. All architecture tests still passed (exit 0). They still passed with `content.comment.internal` depending on both `content.post.internal.PostServiceImpl` and `content.internal.MarkdownImpl`. With the original rule the same file fails.

The fixtures only have two sibling units (`archfixture.other` and `archfixture.sample`), with no slice inside a module. None of the examples listed under criterion 7 exists as a test. The rule is correct today; nothing protects it. `ModularityTest` does not cover this, because to Spring Modulith the slices are one module (the plan's Problem section says so).

### 3. Each half of the `Impl` rule can be removed with the tests green (criterion 18)

- Removing `isInternal(impl) &&` from `strayImpls`: exit 0.
- Removing the "implements the contract of its name" condition: exit 0.

The only fixture, `StrayImpl`, violates both conditions at once. It needs one `Impl` in `internal` without the contract, and one outside `internal` that implements it.

### 4. Roots still hold things nobody else uses (request: "apenas interfaces e tipos de dados compartilhados")

Checked by searching `src/main` for every use:

| Root type | Used by | Note |
| --- | --- | --- |
| `security.RateLimitProperties` (`security/RateLimit.kt`) | `security.internal.RateLimiter` only | `@ConfigurationProperties` with the default limits and a `when` in `of()`: configuration and logic of the implementation |
| `security.RateDecision` (same file) | `security.internal.RateLimiter` and `RateLimitFilter` only | internal result type |
| `profile.CourseDto` | `profile.internal.CourseController` and `CourseServiceImpl` only | it is the HTTP body of that controller; `CourseService` does not return it. Its KDoc, "What other modules may know about a course", is not true |

Of `security/RateLimit.kt`, only `RateLimitAction` crosses a unit (through `RateLimitRoutes`). An agent reading the root of `security` or `profile` to use it reads these too, which is what the request wanted to avoid. No test can see this, since all three are data types.

Related: `content.MarkdownSource.trimmed` is the body-trimming rule of AD-042, implemented in a root as a computed property of a `data class`. It passes the test, but it is an implementation in a root. See also 6.

### 5. `ProblemWriter` declares functions no other unit calls (door 2, AD-047)

AD-047: "An interface declares only what another unit calls". Other units (`security.internal.SecurityConfig` and `RateLimitFilter`, `profile.internal.WriteGateFilter`) call only `write`. `enrich` is called only by `shared.internal.ApiExceptionHandler`, and `problem` only inside `shared.internal` (`ApiExceptionHandler`, `ProblemWriterImpl`). Both belong on `ProblemWriterImpl` alone, with the handler depending on it.

The other interfaces (`PostService`, `CommentService`, `CategoryService`, `ContentPolicy`, `Markdown`, `Mentions`, `ContentModerationService`, `ProfileService`, `CourseService`, `WriteGate`, `RateLimitRoutes`, `IdCursor`, `DomainEvents`) have every function called from outside their unit. No test enforces this rule (criterion 6).

### 6. Minor: records

- Door 4 was added to the one-way doors table after approval (commit `64c9f26`), and assumption rows marked `Confirmed? y` were reworded afterwards (`e2c9afa`: the `body` setter went from private to `protected`, `preview(body)` became `preview(text)`). The `Settled mid-build` line records only the three waves, no user approval of these. The blank line before the door 4 row also drops it out of the rendered table.
- AD-014, AD-036, AD-041 and AD-042 stay `active` with text that is now false (pure `object` policy and `Markdown`, `DomainEvents` as a `@Component` class, the `Post.body` setter, `ContentTargetDto.cut`). AD-047 and AD-048 say what moved, but a reader of the old rows alone is misled.
- Stale KDoc in contracts, which are now what an agent reads: `ContentModerationService` cites the superseded AD-008 as "the one public entry of the `content` module for removals"; `ContentTargetDto` says "What the moderation module may know", and `notification` uses it too. `ModularityTest` also cites AD-008.
- Limit of the tooling: a `const val` of a foreign `internal` is inlined by the compiler, and the access rule does not see it (`content.comment.internal` reading a constant of `content.post.internal` passed).

## Request, sentence by sentence

| Request | Result |
| --- | --- |
| dependencies between modules go through concrete implementations | fixed: cross-unit injection is by root interface |
| leave in each root only interfaces and shared data types | mostly; see 4. The named exceptions (`UuidEntity`, `ApiException`, `subjectId`, `isStaff`, `ForumApiApplication`) were chosen by the user per the plan |
| move all concrete implementations to `internal` | done for services, controllers, policies, cursors, filters, listener and config classes; see 4 for what remains |
| architecture tests guaranteeing the invariants | present, with gaps; see 1 to 3 |
| the agent reads only the interface to use a module | KDoc with results and errors is on the interfaces and `packages/api/CLAUDE.md` says to read only roots; see 4, 5 and the stale KDoc in 6 |
| (previous message) controllers inside `internal` | done, all of them |

## Rules and their tests

| Criterion | Holds in the code | Would the test fail if the rule were wrong? |
| --- | --- | --- |
| 1, 5, 11, 14, 15 (placement) | yes, except 4 above | yes for plain classes and objects; not for the cases in 1 |
| 2 (root rule) | yes today | partly; see 1 |
| 3 (detector not vacuous) | yes | yes for the cases the fixtures have |
| 4 (`user_banned` before role) | yes | yes: moving the gate after `AuthorizationFilter` failed `WriteGateCoverageTest` criterion 43 |
| 6 (only externally called functions) | yes for slices; see 5 for `shared` | no test |
| 7, 8 (slice isolation) | yes | production violations are reported (verified), but the rule's own test would not catch a wrong rule; see 2 |
| 9 (`openapi.json`) | yes, no diff | `OpenApiContractTest` fails on a stale file; identity with the base was checked by `git diff` |
| 10 (`body_text`) | yes | yes: dropping the write in `Post.rewrite` failed `PostServiceSearchTest` criterion 25 |
| 12 (V28) | yes | yes: breaking the pattern in V28 failed the criterion 12 test. It runs the file's statement on a prepared row, then resubmits |
| 13 (event shapes) | yes | existing `EventContractTest`, samples unchanged |
| 16 (every package covered) | yes, no list of pending units | not separately tested |
| 17 (publisher) | yes | yes: a class depending on `ApplicationContext` in `notification.internal` failed it |
| 18 (`Impl` naming) | yes | no for each half alone; see 3 |
| 19 (`ModularityTest`) | yes | yes: `moderation` using `content.post.internal.PostServiceImpl` failed it |
