# OpenAPI ready for client generation

**Approved**: 2026-12-05 - user: "implemente"
**Settled mid-build:** "depois implemente um teste para validar que todo endpoint tem pelo menos um 2xx e todo o resto é mapeado para ProblemDetail"; "coloque o atributo da anotação `tags` no controlador quando possível, assim como /api/v1"; to "Incluo o F2 nesta feature?" (the moderation routes that declare none of their own 4xx): "Sim"; "você não deve criar um teste para cada módulo declarar os erros no openapi. Em vez disso, crie uma convenção no CLAUDE.md para especificar todos os @ApiResponse" / "Isso não escala"
**Review:** sent at 759fb5b
**Fix pass:** done - F1: a property omitted when null is neither required nor nullable also when it is an object (checked by adding the annotation to `PostResponse.author`, no test keeps it); the annotation on a class is not read, so `packages/api/CLAUDE.md` asks for it on the property; F3: the typing test walks nested, parameter and body schemas; F4: the wording of AD-064 and of the convention says what the tests enforce. F2: the four moderation writes declare their 400, 404, 409 and 422 (criterion 14, asked of the user; held by the convention in `packages/api/CLAUDE.md`, with no test of its own)

## Problem

`packages/api/openapi.json` does not describe what the API answers, and the web client is to be generated from it.
Measured on `c2c89bc`: of 44 operations, 18 declare no success response; of 199 responses, 59 of the 4xx point at the
success schema instead of `ProblemDetail`; `ProblemDetail.status` has no type; 12 `operationId`s carry a numeric suffix
(`list_1`, `create_3`), others say nothing (`get`, `delete`, `find`) and the tags are controller class names; required
request fields accept `null`; response fields that are always sent are optional; closed sets of values and bounds are
plain strings and integers; a 403 text written on a controller is replaced by a generic one, and one route that answers
403 does not declare it. Whoever writes `packages/web` would get hooks without a success type, errors typed as success
and names that change when a controller is added.

When this ships, a client generated from `openapi.json` has a success type for every call that returns a body, one error
type for every 4xx, a stable readable name for every operation and types that match what the API accepts and sends. The
API behaves exactly as before.

## Shape

This reuses springdoc's code-first generation, the one customizer of `docs` and the committed spec checked by
`OpenApiContractTest` instead of editing `openapi.json` or adding a second description. Nothing here changes an outcome
of a request; every rule about the spec is asserted over the generated document by integration tests in
`integration.web`.

1. controllers of every module (exist) - declare the success status, the `operationId`, the tag and the values of their parameters (doors 1 and 2)
2. request and response types (exist) - say what may be `null` and which values are accepted (door 3)
3. `docs` (exists) - the customizer applies what holds for every operation: 4xx as `ProblemDetail`, the generic 403 only where no text was written
4. out: `/v3/api-docs`, committed as `openapi.json` by `./gradlew updateOpenApi` and compared by `OpenApiContractTest` (exists)

```mermaid
flowchart LR
    C["1. controllers (exists)"] --> G["springdoc (exists)"]
    T["2. request and response types (exists)"] --> G
    G --> D["3. docs (exists)"]
    D --> O["4. openapi.json, OpenApiContractTest (exists)"]
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nothing |
| stored data | nothing to migrate |
| readers | `openapi.json` and the Scalar page at `/docs` show new names, groups and types; no client is generated from the old names yet |
| convention | a new route has to declare its success status, `operationId` and tag, or the build fails; written in `packages/api/CLAUDE.md` (AD-064). A 200 declared without `@ResponseStatus` is not caught where springdoc infers it |

Data: none - only the description of the API changes.

## Surface

None - no route is added and no path, request, response or status changes at run time; only their description in
`openapi.json`.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. names of the operations, which the web client binds to | `@Operation(operationId = "getPost")` on every handler, verb then resource in camelCase, as in the table under criterion 7; one tag, `@Tag(name = "posts")` on the controller, or `tags = [...]` on each `@Operation` of a controller that serves more than one resource | names taken from the Kotlin method: renaming a method renames the client's hook, and two equal names get a silent suffix |
| 2. how a success status is declared | `@ResponseStatus(HttpStatus.OK)` beside `@ApiResponse`, as 201 and 204 are declared today | `@ApiResponse(responseCode = "200", useReturnTypeSchema = true)`: same spec, a second way of saying what the project already says with `@ResponseStatus` |
| 3. nullability in the spec | request: a required property never admits `null`, an optional one may (AD-013). Response: every property that is always sent is required, typed with `null` when it can be null; one omitted when null (`@JsonInclude(NON_NULL)`) is optional and never `null`. Kotlin request types stay nullable, so an absent field still answers `validation_failed` | non-null Kotlin request types: an absent field would fail in the JSON reader and change the error the API answers |

- Doors 1 to 3 go to `.specs/STATE.md` as AD-064 in the first commit of the build
- Nothing else in this change is hard to reverse

## Criteria

### S1: every operation says what it answers (P1)

A generated client has a success type and an error type for every call.

**Acceptance Criteria**

1. The system SHALL declare in the spec, for each of the 44 operations, the success status it answers, with the schema of the body when there is one
   - `GET /api/v1/posts/{id}` → 200 `PostResponse`; `DELETE /api/v1/posts/{id}/vote` → 200 `VoteResponse`; `POST /api/v1/categories` → 201, unchanged; `DELETE /api/v1/posts/{id}` → 204 without content
2. The system SHALL declare every 4xx response of every operation as `application/problem+json` with the schema `ProblemDetail`, keeping the description written on the controller
   - `GET /api/v1/posts/{id}` 404 → `ProblemDetail`, description still names `post_not_found`
3. The system SHALL declare `ProblemDetail.status` as an integer
4. WHERE a controller writes the description of a 403 THEN the spec SHALL show that description, and otherwise the generic one
   - `PUT /api/v1/posts/{id}/vote` → names `user_banned` and `course_not_allowed`; `POST /api/v1/courses` → the controller's text
5. The system SHALL declare 403 on every route under `/api/v1/moderation/**` and `/api/v1/admin/**`, reads included
   - `GET /api/v1/moderation/reports` → 403 present; `GET /api/v1/posts/{id}` → no 403; `POST` and `DELETE /api/v1/me/deletion` → no 403, as today
6. IF an operation has no 2xx response, or a 4xx response without `ProblemDetail`, or a schema property has neither a type, a reference nor a composition THEN the test suite SHALL fail

### S2: every operation has a stable name (P1)

The generated client has readable names grouped by resource.

**Acceptance Criteria**

7. The system SHALL give the operations these `operationId`s and one tag each

   | Tag | `operationId` (route) |
   | --- | --- |
   | `posts` | `createPost` (POST `/categories/{categoryId}/posts`), `listCategoryPosts` (GET, same), `searchPosts`, `getPost`, `updatePost`, `deletePost`, `votePost` (PUT vote), `removePostVote` (DELETE vote), `reportPost` |
   | `comments` | `listComments`, `createComment`, `updateComment`, `deleteComment`, `voteComment`, `removeCommentVote`, `reportComment` |
   | `categories` | `listCategories`, `createCategory`, `updateCategory` |
   | `courses` | `listCourses`, `createCourse`, `updateCourse` |
   | `me` | `getMe`, `updateMe`, `exportMyData`, `getAccountDeletion`, `requestAccountDeletion`, `cancelAccountDeletion` |
   | `moderation` | `banUser`, `unbanUser`, `removePost`, `removeComment`, `listReportCases`, `resolveReportCase`, `listPostAttachmentsForModeration` |
   | `notifications` | `listNotifications`, `getUnreadNotificationCount`, `markNotificationRead`, `markAllNotificationsRead` |
   | `attachments` | `requestAttachmentUpload`, `confirmAttachmentUpload` |
   | `admin` | `listPendingIdentityDeletions`, `confirmIdentityDeletion` |
   | `health` | `getHealth` |

8. IF two operations share an `operationId`, or one ends in `_` and digits, or an operation has not exactly one tag of the list above THEN the test suite SHALL fail

### S3: the types match what the API accepts and sends (P1)

The generated types and validators refuse what the API refuses and accept what it sends.

**Acceptance Criteria**

9. The system SHALL NOT admit `null` in a required property of a request body
   - `CreatePostRequest.title` → `string`; `VoteRequest.value` → `integer`; `CreateCommentRequest.parentId`, optional → still admits `null`
10. The system SHALL declare as required every property of a response body that is always sent, admitting `null` exactly in those that can be null
    - `PostResponse.title` and `.author` → required, may be null; `FeedPage.nextCursor` → required, may be null; `CommentResponse.replies` → optional, not null; `PostResponse.id` → required, not null
11. The system SHALL declare these accepted values
    - `VoteRequest.value`: 1, -1; `period` of the feed: `day`, `week`, `month`, `all`, default `week`; `status` of the report queue: `OPEN`, `RESOLVED`, default `OPEN`
12. The system SHALL declare `limit` with minimum 1, maximum 50 and default 20 on the feed, the search, the comments, the notifications and the report queue, and `q` of the search as required with 2 to 100 characters
13. The system SHALL answer every request as before this change
    - `VoteRequest` without `value` → 400 `validation_failed`; `limit=51` → 400 `validation_failed`; the existing tests pass unchanged except those that read the spec

14. The system SHALL declare on the moderation writes the errors they answer
    - `banUser` → 400 `validation_failed`, 404 `user_not_found`, 422 `cannot_ban_self`; `unbanUser` → 404 `user_not_found`; `removePost` and `removeComment` → 400 `validation_failed`, 404 `post_not_found` / `comment_not_found`, 409 `content_removed`

## Out of scope

| Excluded | Why |
| --- | --- |
| Kubb configuration, generated code, any Node dependency | asked: it belongs to `web-foundation` |
| An enum for `MeResponse.roles`, or filtering it | asked: stays a list of strings; the API sends every realm role |
| Server URL and Keycloak addresses in the spec | the client sets its own base URL; deploy is Fase 4 |
| Listing in each operation exactly the `code`s it can answer, as types | `ProblemDetail.code` stays one enum; the codes of a route stay in the descriptions |
| Versioning the API | no path or message changes |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Naming of operations and tags | verb then resource, tags by resource | asked | y |
| `reportPost` and `reportComment` | tagged by what is reported (`posts`, `comments`), not `moderation` | any user calls them, and the path is the resource's | n |
| `q` of the search | declared required, 2 to 100 characters | the API already refuses anything else; it trims first, so a client validating the raw text is stricter only with spaces around it | n |
| A 403 text written on a controller that leaves out `forbidden` | shown as written | the author of the route wrote it; `code` is still in the shared enum | n |
| Language of names and spec texts | English, as today | AD-044 keeps the API's messages in English | n |

**Open questions:** none - all resolved or logged above.

## Sources

- `request.md` - the user's messages and the proposal they answer
- `.specs/STATE.md` - AD-005 (code-first spec, committed and checked), AD-013 (omitted and `null` in requests), AD-046 (where tests go), AD-057 (the deletion routes carry no automatic 403)
