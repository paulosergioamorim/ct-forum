# Review: markdown

Revisado: `364a7fa..77d06b7`, mais a linha `**Review:**` não commitada em `plan.md`.

## Veredito

**Não está correto: um corpo dentro dos limites de tamanho derruba a leitura do Markdown (F1).** A rota responde 500, a lista de notificações de quem recebeu um texto assim deixa de abrir e, se ele já estiver gravado em um post, a migration V25 falha e a API não sobe. Fora isso, os critérios 1 a 25 têm implementação e teste, e a suíte passa. Há uma divergência sobre links automáticos que pede decisão do usuário (F2) e dois problemas menores (F3, F4).

## Como foi verificado

- Leitura do pedido, do plano, de `STATE.md`, do diff e dos testes novos.
- `./gradlew build --rerun-tasks` no repositório: sucesso, 411 testes, 0 falhas.
- Sondas chamando `content.Markdown` direto, com as classes do jar construído, e um fuzz próprio de 600 mil corpos com peças que o fuzz da feature não usa (`\r`, `\u0000`, NBSP, form feed, U+2028, BOM). Esse fuzz não achou exceção nem resultado instável; o defeito F1 veio de corpos grandes montados à mão.
- API do jar em um Postgres 18 e um Keycloak 26.8 descartáveis (portas 55432, 58180 e 58080), removidos depois. Para os dados anteriores à feature: schema levado até a V23 (`spring.flyway.target=23`, `ddl-auto=none`), posts inseridos por SQL, e a API reiniciada sem o alvo. O comentário antigo com tabela foi simulado por `UPDATE` nesse banco descartável. A stack do compose não foi iniciada.
- 19 mutações em uma cópia de `packages/api` no scratchpad, rodando `--tests '*Markdown*'`.
- A feature não tem tela nem capturas.

## O pedido, frase a frase

| Trecho | Situação |
| --- | --- |
| "desenvolva a inserção do markdown" | Entregue em posts e comentários, com o defeito F1. |
| "não seria melhor não permitir menções a usuários que não existem?" | **Não aparece no plano**, nem em critério, premissa ou "Out of scope". O comportamento continua o do critério 19 de `notificacao-mencao`: publica sem erro e sem aviso. É uma pergunta, não uma ordem, mas não há registro da resposta; vale confirmar com o usuário. |
| "como é resolvido os pontos de @Transactional e etc?" | `@Transactional` em código não menciona ninguém (critério 1). Fora de código continua sendo menção. |
| "e se o conteúdo fosse necessariamente em markdown" | Corpo é CommonMark com GFM (AD-039). O título continua texto puro, por decisão registrada. |
| "como resolveriamos o erro 4?" | A mensagem que numera o "erro 4" não está em `request.md`; não há como conferir. |
| "nova branch, que nasce de main" | `feat/markdown` sai de `364a7fa`, o merge da notificação em `main`. |
| "abrangir onerror, onclick= e links javascript" | `onerror` e `onclick` caem na recusa de HTML (400 conferido na API). `[c](javascript:...)` perde o endereço. Ver F2 para `javascript://` escrito sem a sintaxe de link. |
| "NÃO PERMITIR HTML" | 400 `html_not_allowed`, conferido. |
| "concordo com 1 a 5, vídeos entram nos anexos futuros" | Premissas no plano; vídeos no `ROADMAP.md` e em AD-039. |

O que está em "Out of scope" não foi construído.

## Problemas

### F1. Tabela grande em um corpo válido: 500, notificações quebradas e migration que não sobe (alto)

O `TablesExtension` do commonmark 0.33 tem um limite de células e lança `IllegalArgumentException: Aborting parsing because maximum number of cells reached (maxCells = 1000000)`. `Markdown` não trata essa exceção nem limita a tabela. Cada linha curta é completada até o número de colunas do cabeçalho, então o limite cabe em **4.901 caracteres**, abaixo do teto do comentário (5.000) e do post (10.000):

```python
"|" * 816 + "\n" + "-|" * 815 + "\n" + "x\n" * 1226 + "x"
```

Observado na API:

| Ação | Resultado |
| --- | --- |
| criar comentário com esse corpo | 500 `internal_error` |
| criar post | 500 `internal_error` |
| editar comentário | 500 `internal_error` |
| denunciar um comentário já gravado com esse texto | 500 |
| `GET /notifications` de quem tem aviso desse comentário | 500 `internal_error`: a lista inteira deixa de abrir |
| subir a API com um post já gravado com esse texto | `Migration of schema "public" to version "25 - PostBodyTextBackfill" failed!`, o processo sai com código 1 e o schema fica na V24 |

Antes desta feature o corpo era texto livre, então um post assim podia ser gravado e hoje impede o deploy. Contraria o critério 24 e a tabela Surface (as rotas não declaram 500). A fila de moderação lê o mesmo preview e falharia com um caso aberto sobre esse texto (inferido do código; no teste a denúncia falhou antes de o caso existir). Nenhum teste cobre.

Relacionado: logo abaixo do limite o corpo é aceito e caro. 1.000 colunas por 500 linhas (5.004 caracteres, 500 mil células) levaram cerca de 550 ms por leitura na sonda, e os previews releem o corpo a cada listagem. Um limite de tamanho de tabela, ou tratar a exceção na escrita, no preview e no backfill, precisa cobrir os dois casos.

### F2. Endereço automático de outro esquema continua sendo link para o próprio parser da aplicação (médio, pede decisão)

Com o `AutolinkExtension` configurado, `javascript://x%0Aalert(1)`, `data://text/html,x`, `vbscript://x` e `ftp://x/y` escritos soltos viram nó `Link` com esse destino. A API os grava sem alteração. Pior no caso entre `<` e `>`:

- enviado `<javascript://x%0Aalert(1)>`;
- gravado e devolvido `javascript://x%0Aalert(1)` (201, conferido na API);
- relido com o formato da porta 1 (GFM com links automáticos, na biblioteca da porta 2), é de novo um link `javascript:`.

O critério 17 diz que o corpo gravado, "lido de novo, não tem [...] endereço de esquema não permitido fora de código". O critério 13 diz que o link entre `<` e `>` tem o endereço removido; aqui só saem os sinais. O exemplo literal do plano, `<javascript:y()>`, funciona porque sem `//` o texto solto não vira link.

Quem fechou a lacuna foi o builder, em AD-040 ("a bare address whose scheme is not `http`, `https` or `mailto` is plain text, and a front end must not link it"), com `**Settled mid-build:** none`: o usuário não decidiu. A segurança fica dependendo de o front da Fase 4 obedecer. A regra de exibição acrescentada ao `ROADMAP.md` não repete essa obrigação. `MarkdownFuzzTest` relê com um parser **sem** o `AutolinkExtension`, por isso o teste do critério 17 não enxerga o caso.

Efeito menor da mesma escolha: `ftp://x/@ana` avisa `ana`, embora o parser da aplicação o leia como link automático (critério 3).

Levar ao usuário: aceitar a regra do AD-040 (e escrevê-la no critério e no `ROADMAP.md`) ou neutralizar o endereço na escrita.

### F3. Remover o endereço pode mudar o que se lê (baixo)

Os caracteres do texto ficam no fonte, mas, sem os colchetes, passam a ser sintaxe:

| enviado | gravado | efeito |
| --- | --- | --- |
| `[---](x:1)` | `---` | vira linha horizontal; o texto exibido some |
| `[# T](x:1)` | `# T` | vira título |
| `[- a](x:1)` | `- a` | vira lista |
| `[    @ana](x:1)` | `    @ana` | vira bloco de código; a menção deixa de contar |

O critério 13 pede "remover o endereço, manter o texto". São casos de borda e nada inseguro passa. O fuzz da feature só confere que o gravado é subsequência do enviado, o que não detecta mudança no texto exibido.

### F4. O contrato publicado não diz que o corpo é Markdown (baixo)

`openapi.json` não tem nenhuma ocorrência de "markdown". Só as descrições dos 400 mudaram; o campo `body` de requisições e respostas não informa o dialeto, a recusa de HTML fora de código nem que a resposta pode voltar sem um endereço. O plano cita a falta de um contrato para o front como parte do problema.

## Testes por regra

"Morta" significa que ao menos um teste falhou com a regra alterada na cópia.

| Regra (critérios) | Teste | Falharia se a regra estivesse errada? |
| --- | --- | --- |
| código não menciona (1) | `MarkdownMentionTest`, `MarkdownMentionNotificationTest` | Sim, mutação morta. |
| texto exibido menciona (2) | idem | Sim, pelos exemplos do critério (leitura; a mutação de código também o derruba). |
| `\@`, link automático (3) | `MarkdownMentionTest` | Sim, duas mutações mortas. Não cobre esquema fora da lista (F2). |
| edição avisa só o novo (4) | `MarkdownMentionTest`, `MarkdownMentionNotificationTest` | Sim. |
| fronteira, caixa, teto, respondida (5) | `MarkdownMentionTest` e os testes de notificação existentes | Sim (leitura). |
| aparar o corpo (6) | `MarkdownMentionTest`, `MarkdownMentionNotificationTest` | Sim, mutação morta. |
| HTML recusado, sem gravar nem publicar (7) | `MarkdownAcceptTest`, `MarkdownWriteTest` | Sim (leitura: código, linhas e contagem de eventos). |
| HTML em código e `<` solto (8, 9) | `MarkdownAcceptTest`, `MarkdownWriteTest` | Sim (leitura: compara o corpo inteiro). |
| ordem dos erros na edição (10) | `MarkdownWriteTest` | Sim, mutação morta (aceitar antes das checagens, em comentário). |
| só o título de post antigo (11) | `MarkdownWriteTest` | Sim (leitura). |
| imagem recusada, HTML vence (12) | `MarkdownAcceptTest`, `MarkdownWriteTest` | Sim, mutação de precedência morta. |
| esquemas removidos e mantidos (13, 14) | `MarkdownAcceptTest` | Sim, mutações de caixa, de tabs e de definição mortas. |
| link em código intacto (15) | `MarkdownAcceptTest` | Sim (leitura). |
| resto do corpo intacto (16) | `MarkdownAcceptTest` | Sim, mutações de posição em tabela e de aparo mortas. |
| relido fica limpo (17) | `MarkdownAcceptTest`, `MarkdownFuzzTest` | Para releitura única, sim (mutação morta). Para link automático, não: o fuzz o exclui (F2). |
| comentário vazio (18) | `MarkdownWriteTest` | Sim, mutação morta na criação. |
| preview sem marcação (19, 20) | `MarkdownPlainTextTest`, `MarkdownPreviewTest` | Sim, mutações em post e comentário mortas. |
| limites do preview (21) | `MarkdownPlainTextTest`, `MarkdownPreviewTest` | Sim, mutação do corte morta. |
| busca sem endereços, com texto e código (22, 23) | `MarkdownSearchTest` | Sim, mutação no SQL da V26 morta. |
| posts existentes (24) | `MarkdownSearchMigrationTest` | Sim, mutação de lote único morta. Não cobre corpo que o parser recusa (F1). Conferi à parte, no jar, que a V25 é encontrada: o post antigo foi achado por `calculo` e não pelo endereço. |
| busca após edição (25) | `MarkdownSearchTest` | Sim, mutação no setter morta. |
| limites do parser | nenhum | Não há teste (F1). |

`CommentTest` teve duas asserções alteradas para o aparo novo; as mudanças correspondem ao critério 6.

## Observações sem ação obrigatória

- Em HTML já gravado, um bloco HTML sai inteiro do preview e da busca, inclusive o texto legível dentro dele, e o texto alternativo de imagem antiga também. Está dentro da premissa "preview e busca o omitem".
- Não conferi se 0.33.0 é a versão mais recente do commonmark-java.
