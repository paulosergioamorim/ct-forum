# Markdown no corpo de posts e comentários

**Approved**: 2026-12-04 - user: "@.specs/features/markdown/ implemente"
**Settled mid-build:** 2026-12-04, endereço solto de outro esquema (`javascript://x`, `ftp://x`, ou o que sobra de `<javascript://x>`) - user: "Recusar com 400" (criterion 26, AD-042)
**Review:** sent at 77d06b7
**Fix pass:** done - F1: no máximo 20000 células de tabela por corpo (400 `validation_failed`), e um corpo já gravado acima do limite do parser é lido sem tabelas, na leitura e na migration; F2: endereço solto de outro esquema é 400 `link_not_allowed` (decisão do usuário, criterion 26), e o fuzz relê com links automáticos; F4: o campo `body` das requisições descreve o formato no `openapi.json`. F3 não mudou: remover os colchetes pode fazer o texto virar outra marcação (`[# T](x:1)`), e evitar isso exigiria inserir escapes no corpo, contra o critério 16

## Problem

O corpo de posts e comentários é texto sem formato definido. Quem estuda cola código num fórum universitário sem um jeito de marcá-lo, e a leitura de menções não distingue código de texto: `@Override` avisa quem tiver o nickname `override`. O front da Fase 4 não tem um contrato do que exibir, nada limita HTML, link `javascript:` ou imagem externa no que é gravado, e os previews cortam o texto como foi digitado. O pedido é uma frase ("desenvolva a inserção do markdown"), sem evidência além da conversa registrada em `request.md`.

Quando isto for entregue, o corpo é Markdown sem HTML para todos os clientes da API: menção em código não avisa ninguém, HTML e imagens são recusados, links de esquema não permitido não são gravados, e preview e busca trabalham com o texto sem marcação.

## Shape

Reaproveita as regras de menção, os eventos e os previews que `content` já tem, trocando só a forma de ler o corpo. As regras (o que é código, o que é recusado, removido, mencionado e exibido) rodam em objetos puros de `content` (AD-014) cobertos por testes unitários, e as rotas e a busca por testes de integração com Testcontainers.

A feature depende de `feat/notificacao-mencao`: a branch `feat/markdown` nasce de `main` depois que ela for mesclada.

1. `POST` ou `PATCH` de post ou comentário -> `content` (exists) - lê o corpo como Markdown (doors 1 e 2), recusa HTML e imagem (door 5) e remove os links não permitidos (door 3)
2. `content` (exists) - grava o corpo, resolve as menções lidas do texto em `profile` (exists) e publica os eventos já existentes
3. `content` (exists) - grava no post o texto sem marcação, que a busca indexa (door 4)
4. out: `moderation` (exists) e `notification` (exists, depois do merge) recebem de `content` o preview sem marcação

```mermaid
sequenceDiagram
    participant U as Cliente
    participant C as content
    participant P as profile
    participant M as moderation e notification
    U->>C: 1. publica ou edita o corpo
    C->>C: 1. lê o Markdown, recusa HTML e imagem, limpa os links
    C->>P: 2. resolve as menções do texto
    C->>C: 3. grava o corpo e o texto para a busca
    C-->>U: 2. conteúdo gravado
    M->>C: 4. pede o preview
    C-->>M: 4. texto sem marcação
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `body` era texto livre, agora é CommonMark com extensões GFM e sem HTML; o título continua texto puro. Quem lê `body` hoje: respostas de post e comentário, previews, busca e menções |
| stored data | `post` ganha o texto sem marcação, preenchido para os posts existentes; o `body` já gravado não é reescrito |
| readers | fila de moderação e lista de notificações passam a receber preview sem marcação; a busca deixa de achar endereços de link (AD-041) |
| contract | corpo com HTML, imagem, endereço solto de outro esquema ou tabelas com mais de 20000 células passa a ser recusado, e o que é aceito pode voltar sem o endereço de um link; o começo do corpo deixa de ser aparado como o resto do texto (AD-013): a indentação da primeira linha é mantida (AD-042) |

```mermaid
erDiagram
    category ||--o{ post : "agrupa"
    post ||--o{ comment : "recebe"
```

New: um dado em `post`, o texto sem marcação. One-way constraints: o índice de busca passa a ser derivado dele (door 4).

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `POST /api/v1/categories/{categoryId}/posts` | `body` em Markdown | `body` sem link não permitido | `201`, `400`, `401`, `403`, `404`, `429` | como hoje |
| `PATCH /api/v1/posts/{id}` | `body` em Markdown | `body` sem link não permitido | `200`, `400`, `401`, `403`, `404`, `409`, `422` | só o autor, como hoje |
| `POST /api/v1/posts/{postId}/comments` | `body` em Markdown | `body` sem link não permitido | `201`, `400`, `401`, `403`, `404`, `409`, `422`, `429` | como hoje |
| `PATCH /api/v1/comments/{id}` | `body` em Markdown | `body` sem link não permitido | `200`, `400`, `401`, `403`, `404`, `409`, `422` | só o autor, como hoje |
| `GET /api/v1/posts/search` | como hoje | resultados sobre o texto sem marcação | `200`, `400`, `401` | como hoje |
| `GET /api/v1/notifications` | como hoje | `preview` sem marcação | `200`, `400`, `401` | como hoje |
| `GET /api/v1/moderation/reports` | como hoje | `preview` sem marcação | `200`, `400`, `401`, `403` | como hoje |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. formato do corpo | `body` de post e comentário é CommonMark com as extensões GFM de tabelas, tachado e links automáticos, sem HTML; a API guarda o fonte | CommonMark puro: o usuário preferiu o que estudantes já conhecem |
| 2. dependência nova | `org.commonmark:commonmark` com `commonmark-ext-gfm-tables`, `commonmark-ext-gfm-strikethrough` e `commonmark-ext-autolink`. Versão confirmada ao adicionar | expressão regular sobre o fonte: erra os limites entre código e texto |
| 3. remoção de link na escrita | o `body` gravado não tem, fora de código, endereço de link de esquema diferente de `http`, `https`, `mailto` ou relativo; o endereço removido não é recuperável | limpar na leitura: o banco guardaria o link e cada leitor novo teria de lembrar de limpar |
| 4. busca | coluna `post.body_text` com o texto sem marcação; `search_vector` passa a ser gerado de `title` e `body_text` com `portuguese_unaccent`; posts existentes são preenchidos por uma migration Java com a mesma leitura da aplicação | coluna gerada que limpa por expressão regular no SQL: não interpreta Markdown |
| 5. o que é recusado | `400 html_not_allowed` para HTML fora de código; `400 image_not_allowed` para imagem Markdown. Imagens e vídeos entrarão depois como anexos próprios, no S3 da aplicação | remover as tags e salvar: `List<String>` fora de crases perderia texto sem aviso |

- Os formatos 1 e 5 e a regra de exibição do front (links sem conteúdo externo) valem para features futuras: entram em `.specs/STATE.md` e no `ROADMAP.md` (vídeos nos anexos, regra na Fase 4) quando a branch nascer, depois do merge, para não conflitar com as linhas que estão na branch de notificação
- Nothing else in this change is hard to reverse

## Criteria

### S1: menções lidas como Markdown (P1)

Código colado num post não avisa ninguém.

**Acceptance Criteria**

1. IF um `@nickname` está só em código THEN the system SHALL não criar notificação para ele
   - entre crases, em bloco com três crases, em bloco com `~~~`, em bloco indentado → nenhum aviso
2. WHEN um `@nickname` está no texto exibido THEN the system SHALL tratá-lo como menção
   - parágrafo, `**@ana**`, item de lista, célula de tabela, citação com `>`, `~~@ana~~`, texto de um link → avisa
3. IF o `@nickname` está onde não é texto exibido THEN the system SHALL não criar notificação
   - `\@ana`, endereço de um link, link automático como `https://site.com/@ana`, `a@ana.com` → nenhum aviso
4. WHEN o autor edita o corpo THEN the system SHALL avisar só as menções que o texto exibido anterior não tinha
   - `` `@ana` `` que passa a `@ana` → avisa; `@ana` que passa a `**@ana**` → não avisa
5. The system SHALL manter as demais regras de menção: fronteira do `@`, sem diferenciar maiúsculas, título fora, teto de 10 e pessoa respondida
6. WHEN um corpo é criado ou editado THEN the system SHALL remover só as linhas em branco do começo e os espaços do fim, mantendo a indentação da primeira linha
    - corpo que começa com `    @ana` depois de uma linha em branco → gravado começando por quatro espaços, é código, sem aviso; corpo só de espaços e quebras de linha → vazio, o que o comentário recusa com 400 `validation_failed`

### S2: HTML é recusado (P1)

Ninguém grava HTML no corpo.

**Acceptance Criteria**

7. IF o corpo tem HTML fora de código Markdown THEN the system SHALL responder 400 `html_not_allowed` sem gravar e sem publicar evento
   - `<script>x()</script>`, `<b>a</b>`, `<img src=x onerror=y()>`, `<a href="https://x">t</a>`, `<br/>`, `</div>`, `<!-- nota -->`, `<!DOCTYPE html>`, `List<String>` fora de crases → 400
8. WHILE o HTML está entre crases ou em bloco de código Markdown the system SHALL gravá-lo sem alteração
   - `` `List<String>` ``, bloco cercado com `<script>` → gravado como foi enviado
9. WHEN o corpo usa `<` sem formar HTML THEN the system SHALL aceitá-lo
   - `a < b`, `x<3`, `\<div>`, `<https://x.com>`, `<ana@x.com>` → aceito
10. IF uma edição recusada por autoria, estado ou janela também tem HTML ou imagem THEN the system SHALL responder o erro de autoria, estado ou janela
11. WHEN o autor edita só o título de um post antigo que tem HTML ou imagem THEN the system SHALL aceitar a edição

### S3: links e imagens (P1)

Ninguém publica um link que executa algo, nem uma imagem de fora.

**Acceptance Criteria**

12. IF o corpo tem imagem Markdown fora de código THEN the system SHALL responder 400 `image_not_allowed` sem gravar e sem publicar evento
    - `![a](https://x/y.png)`, imagem por referência `![a][r]`, caminho relativo → 400; entre crases → aceito
13. IF um link Markdown, uma definição de referência ou um link entre `<` e `>` usa esquema diferente de `http`, `https` ou `mailto` THEN the system SHALL remover o endereço, manter o texto e salvar
    - `[clique](javascript:y())` → `clique`; `[a][r]` com `[r]: data:text/html,x` → `a`; `<javascript:y()>` → `javascript:y()` como texto; `ftp:` e `tel:` → removidos
    - `[a](JaVaScRiPt:y())`, `[a](javascript&#58;y())` → `a`
14. WHEN um endereço é `http`, `https`, `mailto` ou relativo THEN the system SHALL mantê-lo
    - `HTTPS://x`, `mailto:a@b.com`, `/caminho`, `#ancora`, `pagina.html`, `//host/x` → mantidos
    - `[foto](https://x/y.png)`, `\![a](https://x/y.png)` → aceitos, são links
15. WHILE um link está entre crases ou em bloco de código Markdown the system SHALL gravá-lo sem alteração
16. The system SHALL gravar sem alteração o resto do corpo, fora dos endereços removidos
17. The system SHALL gravar um corpo que, lido de novo, não tem HTML, imagem nem endereço de esquema não permitido fora de código
    - uma remoção de link que forma outro link, uma imagem ou HTML → o resultado também é limpo ou recusado
18. IF o corpo de um comentário fica vazio depois da remoção THEN the system SHALL responder 400 `validation_failed` sem gravar
    - comentário só com `[](javascript:y())` → 400

26. IF o corpo tem, fora de código, um endereço solto que o Markdown lê como link com esquema diferente de `http`, `https` ou `mailto` THEN the system SHALL responder 400 `link_not_allowed` sem gravar e sem publicar evento
    - `javascript://x`, `ftp://x/y`, `<ftp://x/y>` → 400; entre crases, como texto de um link ou sem `//` (`ftp:y`) → aceito

### S4: preview sem marcação (P2)

Quem lê uma notificação ou a fila de moderação vê texto, não marcação.

**Acceptance Criteria**

19. The system SHALL devolver nos previews o texto exibido do corpo, sem marcação Markdown e sem endereços de link, com os blocos separados por um espaço
    - `**oi** [aqui](https://x)` → `oi aqui`; `> citado` → `citado`; dois parágrafos `a` e `b` → `a b`
20. The system SHALL manter no preview o conteúdo de código
    - `` use `List<String>` `` → `use List<String>`
21. The system SHALL manter os limites atuais, aplicados depois de retirar a marcação, sem partir um caractere
    - notificação: até 200 caracteres no total; fila de moderação, post: título, quebra de linha e os primeiros 200 do texto

### S5: busca sobre o texto (P2)

A busca acha o que se lê, não a marcação.

**Acceptance Criteria**

22. WHEN um usuário busca um termo que está só no endereço de um link THEN the system SHALL não devolver o post por esse termo
23. WHEN o termo está no texto exibido ou em código THEN the system SHALL devolver o post, sem diferenciar acentos
24. WHEN a migration é aplicada THEN the system SHALL manter encontráveis os posts já existentes, sem alterar o `body` deles
25. WHEN o corpo de um post é editado THEN the system SHALL buscar pelo texto novo

## Out of scope

| Excluded | Why |
| --- | --- |
| Renderização e editor | front, Fase 4 |
| Anexos de imagem e vídeo no S3 da aplicação | entram depois, como feature própria |
| Player, miniatura ou prévia de link no front | o front exibe links como links, sem conteúdo externo; vale na Fase 4 |
| Markdown no título | o título continua texto puro, exibido sempre como texto |
| Markdown em motivo de denúncia, categoria e curso | só o corpo de post e comentário |
| Reescrever o `body` já gravado | só há dados de desenvolvimento |
| Menção escolhida por autocompletar | front, Fase 4 |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Branch | `feat/markdown` nasce de `main` depois do merge da notificação | usuário: "Esperar o merge" | y |
| Dialeto | CommonMark com GFM (tabelas, tachado, links automáticos) | usuário escolheu "CommonMark + GFM" | y |
| Menções | citação e texto de link avisam; `\@` e endereço de link não | usuário escolheu "Citação e link avisam" | y |
| Preview | sem marcação | usuário escolheu "Texto sem marcação" | y |
| HTML | recusado fora de código; substitui as escolhas anteriores de aceitar e limpar | usuário: "acho que é melhor então NÃO PERMITIR HTML"; escolheu "Recusa com 400" | y |
| Links | endereço removido e o resto salvo; só `http`, `https`, `mailto` e relativos | usuário: "a policy também deve abrangir onerror, onclick= e links javascript"; escolheu "Remove e salva" e "Só http, https, mailto" | y |
| Endereço solto de outro esquema | recusado com 400 `link_not_allowed` | usuário: "Recusar com 400", sobre o achado F2 da revisão | y |
| Imagens | recusadas | usuário: "imagens vão ser adicionados depois como anexos a parte, salvos no s3 da aplicação, não admite imagens vindas de fora" | y |
| Título | texto puro | usuário escolheu "Texto puro" | y |
| Busca | indexa só o texto | usuário escolheu "Indexar só o texto" | y |
| HTML e imagem no mesmo corpo | responde `html_not_allowed` | usuário: "concordo com 1 a 5" | y |
| HTML já gravado | não é reescrito; preview e busca o omitem; editar o corpo exige retirá-lo | usuário: "concordo com 1 a 5" | y |
| Limites de tamanho | valem sobre o texto enviado, depois de aparado, marcação incluída | usuário: "concordo com 1 a 5" | y |
| Começo do corpo | removidas só as linhas em branco do começo e os espaços do fim | usuário: "concordo com 1 a 5" | y |
| Links no front | sem player, miniatura ou prévia de conteúdo externo | usuário: "concordo com 1 a 5" | y |
| Vídeos | anexos futuros, junto das imagens | usuário: "vídeos entram nos anexos futuros" | y |

**Open questions:** none - all resolved or logged above.

## Sources

- `request.md` - o pedido e as mensagens anteriores, verbatim
- Respostas do usuário às perguntas desta fase, citadas em `Assumptions`
- `.specs/STATE.md`, AD-014, AD-023 e AD-032 - policy pura e busca atual
- https://github.com/commonmark/commonmark-java/releases - biblioteca de Markdown
