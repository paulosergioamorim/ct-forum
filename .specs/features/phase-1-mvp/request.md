# Request: phase-1-mvp

Saved verbatim, 2026-12-01. Captures: none.

> Escreve o plano da Fase 1 com as ondas

Context the user gave earlier in the same conversation (also verbatim):

> analise na etapa 1 o que pode ser desenvolvido em paralelo com subagents + worktrees. Para mim parece um desenvolvimento bem linear. Considere um teto de 2-3 subagents

The Phase 1 scope is the "Fase 1 — MVP" section of `ROADMAP.md` (F1-S1 to F1-S7). The wave proposal agreed in that conversation:

- Wave A: agent 1 = S1 then S7a (ban state in `profile`); agent 2 = S2 then S3 (`content`); agent 3 = throwaway `ltree` + Hibernate mapping spike.
- Serial integration, freezing the shared interfaces.
- Wave B: agent 1 = S5 comments; agent 2 = S6 votes (polymorphic target, posts first); agent 3 = S4 feed `new` with cursor pagination.
- Serial: S4 `top`, votes on comments, S7b (removal and banned-cannot-write checks), final review.
- Ceiling of 3 subagents, each in its own git worktree.

Already built since the wave proposal: `UserProfileDto` and `profile.internal` (AD-009), Spring Modulith `ModularityTest` (commit 5d135f6).
