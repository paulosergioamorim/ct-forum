# Request (verbatim)

Pesquise a próxima etapa do ROADMAP

(follow-up, after the research on Phase 3 was presented, ordering suggested: rate limit first)

pesquise na internet

sim

Skill args: Fase 3 do ROADMAP (Qualidade do feed e proteção), começando pelo rate limit e anti-spam por usuário. Usar os achados da pesquisa web desta conversa.

Captures: none.

Context: ROADMAP.md Phase 3 item "Rate limit e anti-spam na API: limites por usuário (`sub` do JWT) e por ação (posts, comentários, votos, denúncias), resposta 429 com `Retry-After` e `code` estável. O limite por IP fica no Caddy (Fase 4)." Phases 0-2 are built and reviewed.

Research findings used (web, this session): per-`sub` token bucket in a servlet filter (Bucket4j); 429 with standard `Retry-After` in whole seconds rounded up; the Bucket4j Spring Boot starter lists no Spring Boot 4 support (use plain Bucket4j, confirm version); in-memory buckets are per instance.

## Answers

Round 1 (user picked the recommended option on all four):
- Scope: only per-user (`sub`) and per-action rate limit; duplicate-content and new-account rules are out.
- Counted actions: create post, create comment, vote (PUT), report. Edit, delete, vote removal, moderation and admin routes are free; reads are free (IP limit is Caddy's, phase 4).
- MODERATOR and ADMIN are exempt.
- Counters in memory, per instance (plain Bucket4j); revisit in phase 4 if more than one replica.

Round 2 (user picked the recommended option on both):
- Values (moderate): posts burst 3, +1 per 5 min; comments burst 10, +1 per 30 s; votes burst 60, +1 per 1 s; reports burst 5, +1 per 2 min. Kept in configuration.
- Every attempt on a counted route spends a token, whatever the domain answer (400, 404, 403, 409).
