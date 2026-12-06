# Review: openapi-codegen

Reviewed `c2c89bc..759fb5b` plus the uncommitted `Review:` line in `plan.md`.

## Verdict

**Approved with findings.** The request and criteria 1-13 are met for the 44 operations that exist today. One latent
defect in the nullability rule (F1) is not caught by any test. F2 is an older gap that the plan does not cover and the
user should know about. F3 and F4 are minor.

## What was run

- `./gradlew build` (tests, ktlint, committed spec check) on a `git archive` copy of HEAD in the session scratchpad:
  BUILD SUCCESSFUL, 655 tests, 0 failures, 0 errors, 0 skipped.
- 11 mutations in that copy, running `*OpenApiContractTest` for each (13 tests per run).
- A script comparing `openapi.json` at `c2c89bc` and HEAD: operations without 2xx 18 -> 0; 4xx without `ProblemDetail`
  59 -> 0; responses 225 -> 244. No response or required property was removed. The only changed response descriptions are
  20 403s that now show the controller's text. The only added non-200 response is the 403 of
  `GET /moderation/reports`.
- No screen and no captures, so the app and the compose stack were not started. Nothing was stubbed and no data was
  touched (tests use Testcontainers).
- Not done: no third-party OpenAPI 3.1 validator or client generator was run. I tried `npx @redocly/cli lint` on a copy
  of the spec; the permission classifier denied the command and I did not retry. Kubb is out of scope.

## Request, sentence by sentence

| Message | Built |
| --- | --- |
| 1. "quais as alterações necessárias no schema openapi" | the four groups of the proposal in `request.md` are all in the spec: 2xx and `ProblemDetail`; names and tags; precise types; the two 403 problems; plus the regression tests. `roles` enum left out, listed in Out of scope as asked |
| 2-3. controller example, "não tinha @ApiResponse 200 OK?" | success declared with `@ResponseStatus(HttpStatus.OK)` (door 2) |
| 4-5. "testar as duas em uma worktree", "remova a worktree e dê sequencia ao plano" | results recorded in `request.md`; `git worktree list` shows only the main tree |
| 6. "implemente" | S1-S3 committed one by one; AD-064 in `STATE.md` |
| 7. "um teste para validar que todo endpoint tem pelo menos um 2xx e todo o resto é mapeado para ProblemDetail" | `openapi-codegen criteria 2 and 6`: every operation of the generated spec has a 2xx, and every non-2xx response (500 included, not only 4xx) is only `application/problem+json` with `ProblemDetail`. It fails under mutations M1 and M10. It checks what is declared, not what the API can answer (F2) |

## Rules and their tests

| Criterion | Would the test fail if the rule were wrong? |
| --- | --- |
| 1 success status and body | yes (M10: `getPost` without `@ResponseStatus`). Body schema is compared only for `getPost` and `removePostVote`; the others only need to have one (the committed spec check covers drift) |
| 2 4xx is `ProblemDetail`, description kept | yes (M1). Description kept is asserted on one 404; the script above confirms it for all |
| 3 `status` is integer | yes (M2) |
| 4 controller 403 shown | yes (M3) |
| 5 403 on moderation and admin | yes (M4); negatives asserted on `getPost` and `me/deletion` |
| 6 suite fails on missing 2xx, other error shape, untyped property | yes for the first two; the third only partly (F3) |
| 7 names and tags | yes by reading: exact map of the 44 |
| 8 unique, no suffix, one tag of the list | yes by reading |
| 9 required request property never null | yes (M5) |
| 10 response required and nullability | yes for the rule as a whole (M7, M8, M9). Which fields admit `null` is sampled; not covered for omitted object properties (F1) |
| 11 accepted values | yes (M6 for the integer enum; `period` and `status` by reading) |
| 12 `limit` and `q` bounds | yes by reading: type, minimum, maximum, default on the five routes, `q` required with 2-100 |
| 13 behaviour unchanged | the main diff is annotations plus the `docs` customizers; the only test file changed is `OpenApiContractTest` (additions only); the whole suite passes, including `limit=51` and `{}` on the vote |

## Findings

### F1 (medium, latent): `@JsonInclude(NON_NULL)` on a nullable object property is ignored

Door 3 and AD-064 (3) say a property omitted when null is optional and never `null`, and that `OpenApiContractTest`
fails otherwise.

Evidence (M11): in the throwaway copy I added `@field:JsonInclude(JsonInclude.Include.NON_NULL)` to
`PostResponse.author`. All 13 contract tests passed, the committed spec check included, so the generated spec did not
change at all. After `updateOpenApi` it still says:

```
required: [..., "author", ...]
author: {"oneOf": [{"$ref": "#/components/schemas/AuthorResponse"}, {"type": "null"}]}
```

At run time the key would be left out, while the spec calls it required: a generated validator would refuse a real
response. By reading, `dropNullOfOmitted` (`SchemaNullabilityConfig.kt`) only removes `null` from `types`, never from
`oneOf`, and `requireWhatMayBeNull` then makes the property required. I did not isolate whether the `x-omitted-when-null`
mark also gets lost on such a property. A class-level `@JsonInclude` is also not seen by the `PropertyCustomizer`
(by reading, not run).

No current field is affected: the only use is `CommentResponse.replies`, an array, which comes out right.

### F2 (medium, older than this feature, outside the criteria): four moderation routes declare none of their own 4xx

`ModerationController` has no `@ApiResponse`. The code answers:

| Route | Answers, not declared |
| --- | --- |
| `banUser` | 400 `validation_failed`, 404 `user_not_found`, 422 `cannot_ban_self` |
| `unbanUser` | 404 `user_not_found` |
| `removePost`, `removeComment` | 400 `validation_failed`, 404 `post_not_found` / `comment_not_found`, 409 `content_removed` |

They have only 401, 403 and 500 in `openapi.json`, as at `c2c89bc`. No criterion asks for it and the new tests cannot
see an undeclared response, but the plan's Problem says the spec "does not describe what the API answers", and a
generated client gets no typed 404/409/422 here. Fixing it is annotations only; whether it goes into this feature is the
user's call.

### F3 (low): the "every property is typed" test does not walk nested schemas

`openapi-codegen criteria 3 and 6` iterates only `components.schemas.*.properties`. Inline ones, such as
`ProblemDetail.errors.items.{field,detail}`, inline response schemas and parameter schemas, are not visited, so criterion
6 ("a schema property has neither a type...") is only partly guarded. All of today's nested properties in
`ProblemDetail.errors` are typed.

### F4 (low): `@ResponseStatus(HttpStatus.OK)` is not enforced on every route

AD-064 (2) and the plan's convention row say a new route has to declare its success status or the build fails. By
reading, this holds only when the handler also has an `@ApiResponse`: without any, springdoc infers 200 by itself (as it
did at `c2c89bc`), and the tests, which look at the spec, pass. The spec is still right, so only the wording of the
convention overstates what is enforced.
