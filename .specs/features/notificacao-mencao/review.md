# Review: notificacao-mencao

Revisado: `bffaa1d..2cee5aa`, árvore limpa antes deste arquivo.

## Veredito

**Não está totalmente correto: há dois defeitos de comportamento no limite de menções (F1, F2).** As rotas, os módulos, as portas 1 a 5 e os critérios 1 a 33 têm implementação, e a suíte passa. Há ainda duas lacunas de teste (F3, F4) e um problema menor no `preview` (F5).

## Como foi verificado

- Leitura do diff, do plano, de `STATE.md` (AD-035 a AD-037) e dos testes.
- `./gradlew build` (testes, ktlint, checagem do OpenAPI) em uma cópia de `HEAD` no scratchpad: sucesso, 358 testes, 0 falhas. No repositório, o mesmo comando veio todo `UP-TO-DATE`, por isso a execução na cópia.
- Testes-sonda e quatro mutações, só na cópia, com Postgres do Testcontainers. A stack do compose não foi iniciada e os dados do desenvolvedor não foram tocados. Nenhum estado foi simulado em navegador.
- A feature não tem tela nem capturas.

## O pedido, frase a frase

`request.md` tem uma frase: "vamos começar a desenvolver a feat de notificação e menção, estamos na fase de research: alinhamento entre eu e você para desenvolver a feat".

| Trecho | Situação |
| --- | --- |
| "feat de notificação" | Entregue: aviso de resposta, listagem, contagem de não lidas, marcar uma ou todas. |
| "e menção" | Entregue, com os defeitos F1 e F2 no limite. |
| "fase de research: alinhamento" | O plano registra as perguntas, as respostas e a aprovação ("aprovado. implemente") antes do código. As respostas só aparecem citadas no plano, não em `request.md`, então não há como conferi-las contra uma fonte separada. |

O que está em "Out of scope" não foi construído.

## Problemas

### F1. A pessoa respondida, quando mencionada, consome uma das 10 vagas de menção (médio)

A decisão registrada no meio do build diz "`REPLY` não conta, quem já tem aviso do conteúdo não consome vaga". `ContentPolicy.mentionedUsers` (`content/ContentPolicy.kt`) exclui só o autor antes do `.take(MAX_MENTIONS)`; `Mentions.resolve` não recebe `repliedToSub`. A pessoa respondida entra nas 10 e só depois é retirada por `NotificationPolicy.recipientsOfComment` / `recipientsOfCommentEdit`. A décima pessoa fica sem aviso.

Evidência (sonda): comentário com `@donoDoPost` seguido de 10 outros.

```
create: MENTION=9 perOther=[1,1,1,1,1,1,1,1,1,0] owner=[REPLY]
edit:   MENTION=9 perOther=[1,1,1,1,1,1,1,1,1,0]
```

Esperado: `MENTION=10`, além do `REPLY`. O teste `the reply takes none of the ten places` não pega o caso, porque o corpo não menciona o autor do post.

### F2. A ordem das menções se perde no reenvio, e o limite escolhe as pessoas erradas (médio)

Os eventos levam `mentionedSubs: Set<UUID>` (`content/ContentEvents.kt`). Na primeira entrega o objeto está em memória, na ordem do corpo. No reenvio ele é lido do JSON de `event_publication`, e a ordem não é preservada. `NotificationPolicy.admit` preenche as vagas livres "in the order given", então, numa edição reenviada com menos vagas que menções novas, os avisados são arbitrários. Isso contraria "os 10 primeiros, na ordem em que aparecem" (critério 20, estendido às edições pelo teto total).

Evidência (sonda): post com 8 menções; edição troca o corpo por 10 novas; o listener falha; reenvio. O JSON gravado tem os 10 ids, mas as posições avisadas no corpo foram:

```
rodada 0: [3, 6]
rodada 1: [6, 7]
rodada 2: [0, 7]
esperado: [0, 1]
```

Nenhum teste cobre ordem depois do reenvio: `an edit fills only the places left, in the order of the body` só exercita a primeira entrega. A porta 5 fixa `Set<UUID>`; corrigir pede preservar a ordem na desserialização ou mudar o tipo. Vale fazer antes de existir publicação pendente em algum ambiente (AD-037 §2).

### F3. Menção a nickname gravado com maiúsculas não tem teste (lacuna de teste)

O comportamento está correto (sonda: nickname `MiXed...`, menção em minúsculas, 1 aviso). Mas os nicknames dos testes são todos minúsculos, e a API aceita maiúsculas (`^[A-Za-z0-9_]{3,30}$`). Mutação: trocar `where lower(p.nickname) in :nicknames` por `where p.nickname in :nicknames` deixa os testes `*Notification*` e `*ContentPolicyMention*` verdes. A regra "sem diferenciar maiúsculas" (critério 17) só está testada no lado do texto.

### F4. O teste do critério 8 não cobre origem do tipo post (lacuna de teste)

`criterion 8 - ...` monta a página só com respostas em comentários. Mutação: buscar os posts um a um em `NotificationService.toResponses` deixa os mesmos testes verdes. O código atual faz a busca em lote; falta uma página com vários avisos de `POST`.

### F5. O corte do `preview` pode partir um emoji (menor)

`take(200)` corta por unidade UTF-16. Com um emoji nas posições 200 e 201, `GET /api/v1/notifications` responde 200 com o `preview` terminando em `\uD83D`, um surrogate sem par, tanto para comentário quanto para post. Clientes estritos podem rejeitar ou mostrar um caractere inválido. O corte por caractere já existia em `ContentTargetDto`; a rota nova o expõe a todo usuário.

### Observação para decisão (por leitura, não executada)

Se a publicação de um post com 10 menções falhar e o autor trocar as 10 por outras antes do reenvio, a edição ocupa o teto e as 10 originais nunca são avisadas (`admit` conta só o que já foi gravado). É coerente com "Teto total", mas pesa contra "o aviso é criado depois". Cabe ao usuário dizer se aceita.

## Testes por regra

"Sim" significa que o teste falharia com a regra errada. É julgamento por leitura, salvo onde há "mutação".

| Regra | Falharia? | Nota |
| --- | --- | --- |
| 1, 2, 3 | Sim | HTTP e `NotificationPolicyTest` |
| 4 | Sim | só os próprios, ordem, padrão 20, última página, 401 |
| 5 | Sim | |
| 6 | Sim | nickname atual e corte em 200, comentário e post; não cobre F5 |
| 7 | Sim | os dois estados |
| 8 | Em parte | F4 (mutação sobreviveu) |
| 9, 10, 11 | Sim | |
| 12, 13, 14 | Sim | inclui 9 contra 10 tentativas, idade mínima, 4 contra 6 minutos |
| 15 | Sim | entrega repetida em sequência; a concorrente é coberta pelo teste do teto |
| 16 | Sim | com controle contra regra vazia |
| 17 | Em parte | fronteiras sim; maiúsculas no nickname gravado não (F3, mutação sobreviveu) |
| 18, 19 | Sim | |
| 20 | Sim na criação | mutação no `.take` derrubou o teste; ordem no reenvio sem teste (F2) |
| 21, 22, 23 | Sim | |
| 24, 25, 26, 27 | Sim | |
| 28, 29, 30, 31, 32 | Sim | |
| 33 | Sim | 200 repetições, acima do maior limite (60); `RateLimitActionsTest` lista as duas rotas como livres |
| Teto total de 10 (mid-build) | Em parte | edições e concorrência sim (mutação sem `lockSource` derrubou o teste); "REPLY não conta" não cobre a respondida mencionada (F1) |
| Porta 4, unicidade | Sim | o `ON CONFLICT` depende da constraint |
| Porta 5, eventos só com ids | Sem teste dedicado | conferido por leitura |
