# Request: api-feed-sentinel

The user's message, verbatim (2026-12-09), answering the question "qual próximo passo no code-smel" with the suggestion below, which came from ai-memory (`notes/api-code-smells-2026-12-08.md`):

> Pela nota notes/api-code-smells-2026-12-08.md e pelo que já saiu, o próximo é o item 1 dos cortes de LOC: PostRepository com 12 métodos de feed.

Item 1 of "Maiores cortes de LOC" in that note:

> `PostRepository`: 12 métodos de feed. Com cursor sentinela na primeira página (`UUID(-1,-1)`, `Int.MAX_VALUE`, `Double.MAX_VALUE`, como a busca e a fila de denúncias já fazem), caem para 6. Tornar a categoria opcional (3 métodos) arrisca o uso dos índices `post_category_*_idx`; não recomendado.

The assistant's earlier description of the same step (also read by the user): the `findNew`, `findTop` and `findHot` of `PostServiceImpl` lose the `before == null` and `after == null` branches; the sentinel changes the predicate, so the indexes must be checked with `EXPLAIN`, which the statement-count tests of the feed do not catch.

Captures: none.
