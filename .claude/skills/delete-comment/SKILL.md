---
name: delete-comment
description: Review the comments of this repository or of a path, delete tautological and stale ones, and delete excuses while filing an issue for the hack they cover. Use when the user says "/delete-comment" or asks to clean up comments.
argument-hint: "[path]"
---

# Delete comments

Comments are **not banned** here and there is no lint rule against them: a comment that explains *why*, and the KDoc or TSDoc of a contract, stay.

## Steps

1. List the blocks: `.claude/skills/delete-comment/scripts/list_comments.py [path]`. With no path, the whole repository.
2. Trailing comments are not listed; search for them with `git grep`.
3. Read every block and put it in one category. Open the code when the next line is not enough to decide.
4. Apply the action, then run the check of each package you touched (its `CLAUDE.md` has the command).
5. Report the count per category, the issues filed and what was left in doubt.

| Category | What it is | Action |
|---|---|---|
| Tautology | Only repeats the name, signature or code | Delete |
| Stale | Names code, history or behaviour that is no longer true | Delete; if the rest still explains a why, cut only the stale part |
| Excuse | Justifies a hack that others would copy | Delete and file an issue with `gh issue create`: the files, what is wrong, when it is done |
| Why or contract | A decision, constraint or behaviour the code cannot show | Keep |

A comment that records a large decision nobody has written down belongs in `.specs/STATE.md` as an `AD-NNN` entry. Ask before moving it.

## Never touch

- Flyway migrations (`db/migration/`), SQL or Kotlin: an edit to an applied SQL migration changes its checksum and the application refuses to start.
- Directives: `biome-ignore`, `@vitest-environment`, `/// <reference>`, shebangs.
- Generated or vendored files, such as `gradle-daemon-jvm.properties`, `.claude/`, `.agents/` and `.specs/`.

## Check the claim before deleting as stale

A name in backticks or brackets that no longer appears in the code is the usual sign. Confirm with `git grep` first.
