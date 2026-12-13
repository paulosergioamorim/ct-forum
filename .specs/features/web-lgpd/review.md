# web-lgpd: revisão

Revisado em `3000cc0` (commits depois de `5dc97bc`; nada sem commit antes deste arquivo).

## Veredito

**Aprovado com ressalvas.** O pedido (Q1 a Q9 e o entendimento da rodada 2) e os critérios 1 a 19 estão implementados e se comportam como descrito no app rodando. Não achei defeito funcional. Há três buracos de teste (o primeiro é o que vale corrigir) e um desvio visual pequeno.

## Problemas

### 1. Médio: nenhum teste cobre a ligação do 401 `account_deleted` à tela (critério 17)

Em `features/auth/session.ts`, trocar `accountDeleted: accountStatus.markDeleted` por `accountDeleted: () => {}` deixa todos os testes verdes. `client.test.ts` usa um `accountDeleted` falso, `RequireLogin.test.tsx` chama `accountStatus.markDeleted()` direto e `session.test.ts` não tem caso de `account_deleted`. Se essa linha quebrar, a S3 inteira deixa de funcionar sem aviso. Um caso em `session.test.ts` (iniciar a sessão, responder 401 `account_deleted`, conferir `accountStatus.isDeleted()`) fecha o buraco. Hoje o código está certo (conferido no navegador).

### 2. Baixo: as duas regras de "data local" não são testadas no CI (critérios 2 e 12)

Usar a data UTC no nome do arquivo, ou `timeZone: 'UTC'` em `longDate`, faz os testes falharem com `TZ=America/Sao_Paulo` e **passarem com `TZ=UTC`**. O `ci.yml` não fixa `TZ` (nem a configuração do Vite ou o `test-setup.ts`), e o runner do GitHub usa UTC. Fixar um fuso diferente de UTC nesses testes resolve.

### 3. Baixo: o texto das quatro regras não é testado (critério 7)

`DeletionCard.test.tsx` só conta 4 `listitem`. Trocar "até 90 dias" por "até 30 dias" passa. São prazos prometidos ao usuário. Os textos atuais batem com a captura.

### 4. Cosmético: a opção "Apagar também o texto..." está mais alta que na captura (critérios 1 e 8)

Cerca de 61 px no app contra 54 px em `lgpd-light.png` e `lgpd-apelido-errado.png` (390 px). O texto de duas linhas herda a altura de linha 1.5; o protótipo usa a normal. Um `leading-tight` ou `leading-snug` no botão aproxima.

## Observações (não pedem mudança para cumprir o plano)

- Lido no código, não reproduzido: se uma releitura de `GET /me/deletion` falhar (por exemplo ao voltar o foco à janela), o `QueryState` troca o formulário pelo erro e o que foi digitado se perde. É o padrão do app.
- Com a conta apagada, recarregar um endereço inexistente (`/nope`) mostra "Página não encontrada", porque essa página não chama a API. O critério 17 fala em "IF qualquer chamada responde 401", então está conforme.
- O `packages/web/CLAUDE.md` pede, antes de dar a feature por entregue, a validação por subagente com o Playwright MCP. O MCP não está disponível nesta sessão e não há registro dessa validação na pasta da feature. Esta revisão usou scripts com `@playwright/test`; se isso substitui aquela etapa é decisão do usuário.

## Pedido, frase a frase

| Item | Resultado |
| --- | --- |
| Q1: cartões em `/profile`, ordem, coluna única no desktop | ok (390 px e 1280 px) |
| Q2: baixa na hora, nome com a data, resumo, sem segundo botão | ok |
| Q3: linha "Ações de moderação" mesmo com 0; origem e finalidade só no arquivo | ok (o arquivo real traz `sections`) |
| Q4: limite em toast; apelido sob o campo; sem código de erro | ok |
| Q5: só o apelido; cancelar direto; um toast em cada | ok |
| Q6: tela "Conta excluída" com "Sair", sem novo login | ok |
| Q7: aviso só em `/profile` | ok |
| Q8: só telas | ok (nada em `packages/api`) |
| Q9: frase exata; "Sair" encerra no Keycloak e leva ao login | ok |
| Entendimento: todo usuário logado | ok para `student`, `moderator`, `admin` no app; banido só pelo teste `Profile.test.tsx` (os cartões não têm condição) |
| Fora do plano: API, retenção, alerta | ok, nada feito |

`ROADMAP.md`, AD-101 e `.fallowrc.json` atualizados. `pnpm check` passa.

## Telas contra as capturas

390 px, escala 2. O app rola dentro de um contêiner, então a página inteira foi capturada com viewport de 390 x 2300.

| Captura | Resultado |
| --- | --- |
| `lgpd-light` | igual nos dois cartões, fora o problema 4 |
| `lgpd-dark` | idem |
| `lgpd-exportado` | igual, mais a linha "Ações de moderação" (AD-101) |
| `lgpd-limite` | mesmo texto, em toast (AD-101) |
| `lgpd-apelido-errado` | igual, sem o código na frase (AD-101); problema 4 |
| `lgpd-agendada` | igual |

As demais diferenças (campos novos em "Seu perfil", "Atalhos" sem "Administração" e sem contadores) são anteriores e estão fora do plano.

## Comportamento conferido no navegador

**Com a API real:** ordem dos cartões nos três usuários; exportação do `admin` (200, `forum-meus-dados-2026-12-13.json`, conteúdo igual ao da resposta, contagens no resumo); pedido com apelido errado (422, frase sob o campo, sem toast).

**Com respostas simuladas no navegador** (`page.route`), usuário `bia_rocha`:

- botão desabilitado durante a exportação; 429 com `Retry-After: 1200` diz "20 minutos" e não baixa nada; 500 mostra o `detail` e reabilita o botão (a API já expõe `Retry-After` no CORS);
- corpo enviado `{nickname: 'BIA_rocha', eraseContent}` sem os espaços; a frase do apelido some ao digitar;
- agendar, cancelar (formulário vazio e opção desmarcada), cancelamento recusado (toast e releitura), erro 500 na leitura com nova tentativa só no cartão;
- 401 `account_deleted` no meio da sessão, em `/`, `/profile`, `/admin`, `/moderation`, `/notifications`, `/search`, `/new` e ao recarregar: mesma tela, nenhuma ida ao Keycloak; "Sair" chega ao formulário de login;
- 401 com outro código: um novo login, sem ciclo.

Não conferido no app: que a API aceita o apelido em outra caixa (exigiria criar um pedido real; a SPA envia como digitado).

## Testes: falham se a regra estiver errada?

Verificado por mutação em uma cópia de `packages/web` fora do repositório: 36 mutações, uma por vez, rodando os testes de `features/account`, `features/auth`, `Profile` e `client`.

| Critério | Falha com a regra errada? |
| --- | --- |
| 1 (ordem, banido) | sim; "coluna única" não tem teste (conferido no navegador) |
| 2 (nome do arquivo) | sim; data local só fora de UTC (problema 2) |
| 3 (contagens, frase dos 5 minutos) | sim |
| 4 (desabilita) | sim |
| 5 (minutos, plural, sem cabeçalho) | sim |
| 6 (outro erro) | sim |
| 7 (formulário) | sim para a opção desmarcada; não para o texto das regras (problema 3) |
| 8 (`aria-pressed`) | sim |
| 9 (sem espaços, caixa, `eraseContent`) | sim |
| 10 (toast) | sim |
| 11 (frase sob o campo, sem toast, some) | sim |
| 12 (data, frase dos textos) | sim; data local só fora de UTC (problema 2) |
| 13 (volta ao formulário) | sim |
| 14 (os dois botões) | sim |
| 15 (frase e releitura) | sim |
| 16 (404 contra outro erro) | sim |
| 17 (401 marca, tela no lugar da rota) | sim nas partes; não na ligação entre elas (problema 1) |
| 18 ("Sair") | sim |
| 19 (outro 401) | sim |

## O que a revisão tocou

Nenhum código nem commit; só este arquivo no repositório. No app: logins dos usuários de desenvolvimento, uma exportação do `admin` (sem limite para `ADMIN`), um `POST` recusado com 422 (não cria pedido) e logouts das próprias sessões. Scripts e imagens em `/home/paulosergio/.claude/jobs/e18aa33d/tmp/review/`.

## Validação com o Playwright MCP (2026-12-13, depois do fix pass)

Subagente novo, só com as ferramentas do Playwright MCP, a 390 px (e desktop no critério 1). **Critérios 1 a 19: PASS.**

- Na API e no Keycloak reais: exportação e o limite (429) depois de três, pedido com o apelido em outra caixa (`STUDENT`, `StUdEnT`), apelido errado e vazio (422), cancelamento, e as recusas "já foi pedida" e "não há pedido" em duas abas.
- Com resposta simulada no navegador: usuário banido, contagens zeradas, 500, carregando, `deletion_in_progress`, `account_deleted` e 401 com outro código.
- Todo pedido de exclusão feito com `student` foi cancelado; `GET /me/deletion` terminou em 404.
- Observação, fora desta feature: no novo login do critério 19 saem duas navegações a `/auth`, e a segunda aborta a primeira. O código que refaz o login não mudou nesta branch; não foi conferido no `main`.
