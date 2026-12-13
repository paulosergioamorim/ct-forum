# web-lgpd

**Approved**: 2026-12-13 - user: "@.specs/features/web-lgpd/ aprovado, implemente todo o plano"
**Settled mid-build:** none
**Review:** sent at ab4bf0f
**Fix pass:** done - os quatro achados: teste da ligação do 401 `account_deleted` (critério 17), fuso fixado nos testes de data (2 e 12), texto das quatro regras conferido (7) e `leading-tight` na opção de apagar os textos

## Problem

A API já deixa um usuário baixar os próprios dados, pedir a exclusão da conta e cancelar o pedido (plano `lgpd`), mas a SPA não tem nada disso. Para exercer esses direitos, um estudante precisa usar o Scalar e escrever JSON. Depois que a conta é apagada e até o admin excluir o usuário no Keycloak, o login continua valendo e a SPA mostra um erro em cada tela, sem dizer o que houve. O pedido não traz números sobre esse custo.

Quando isto for entregue, o usuário faz as três coisas em "Perfil", e quem teve a conta apagada vê uma tela que diz isso e deixa sair.

## Shape

Reusa as rotas da API que já existem (nenhuma muda), o cliente e os esquemas gerados pelo Kubb, `QueryState`, `notify`, `rateLimitMessage` e a tela `Perfil`. As regras que mudam o que se vê (as contagens do resumo, o nome do arquivo, a frase de cada recusa, o que o formulário envia, o que um 401 faz com a sessão) ficam em módulos puros, testados pelo Vitest sem navegador.

1. o usuário usa "Baixar meus dados" -> `features/account` (new) - pede a exportação, salva o arquivo e mostra as contagens
2. o usuário pede, lê ou cancela a exclusão -> `features/account` (new) - formulário e estado agendado
3. `api` (exists) - chama `/api/v1/me/export` e `/api/v1/me/deletion`; um 401 `account_deleted` marca a conta como apagada em vez de refazer o login
4. `features/auth` (exists) - com a conta marcada, mostra "Conta excluída" no lugar de qualquer rota
5. out: o arquivo no navegador, o cartão atualizado e o toast por `notify` de `lib` (exists); `pages/Profile` (exists) monta os dois cartões

```mermaid
sequenceDiagram
    participant U as usuário
    participant A as features/account
    participant C as api
    participant G as features/auth
    participant L as lib
    participant P as API
    U->>A: 1, 2. baixar, pedir, cancelar
    A->>C: chamada
    C->>P: 3. /me/export, /me/deletion
    P-->>C: resposta ou ProblemDetail
    C-->>G: 4. 401 account_deleted
    G-->>U: 4. tela "Conta excluída"
    A->>L: 5. notify
    A-->>U: 5. arquivo, cartão e toast
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nada muda de significado |
| stored data | nothing to migrate |
| readers | todo chamador da API: um 401 `account_deleted` deixa de disparar um novo login; os outros 401 continuam como hoje |
| documentos | `ROADMAP.md`, Fase 4: LGPD no front passa a constar como feita |

```mermaid
erDiagram
    USER_PROFILE ||--o| ACCOUNT_DELETION : "pede"
```

New: nothing.

```mermaid
stateDiagram-v2
    [*] --> SemPedido
    SemPedido --> Agendada : "Pedir exclusão da conta"
    Agendada --> SemPedido : "Cancelar exclusão"
    Agendada --> ContaExcluida : 7 dias, a API apaga
    ContaExcluida --> [*] : "Sair"
```

## Surface

None - nothing consumed outside. Nenhuma rota da API nem endereço da SPA muda; os cartões entram em `/profile`.

## Landing

None - só frontend: nenhum esquema, contrato ou dependência nova.

## Criteria

### S1: o usuário baixa os próprios dados (P1)

**Acceptance Criteria**

1. WHEN um usuário logado abre `/profile` THEN the SPA SHALL mostrar, nesta ordem, "Seu perfil", "Atalhos" (só para quem já o vê), "Seus dados", "Excluir conta" e "Sair", em uma coluna em qualquer largura, com os dois cartões novos como em `.specs/features/web-lgpd/captures/lgpd-light.png` e `lgpd-dark.png`
   - `STUDENT`, `MODERATOR`, `ADMIN` e usuário banido veem os dois cartões
2. WHEN o usuário usa "Baixar meus dados" THEN the SPA SHALL baixar `forum-meus-dados-AAAA-MM-DD.json`, com a data local do dia e o conteúdo que a API respondeu
3. WHEN o arquivo é baixado THEN the SPA SHALL mostrar o resumo "Exportação pronta" de `.specs/features/web-lgpd/captures/lgpd-exportado.png`, com as linhas "Perfil", "Posts", "Comentários", "Votos", "Anexos", "Denúncias feitas", "Notificações" e "Ações de moderação", cada uma com a quantidade do arquivo, e "Os links dos anexos expiram em 5 minutos."
   - sem nenhum post → "Posts 0"; `profile` nulo → "Perfil 0"; sem ação de moderação → "Ações de moderação 0"
4. WHILE a exportação está em andamento the SPA SHALL desabilitar "Baixar meus dados"
5. IF a API responde 429 à exportação THEN the SPA SHALL mostrar o toast "Limite de 3 exportações seguidas. Tente de novo em N minutos.", com N = `Retry-After` em minutos arredondado para cima, sem baixar nada (texto como em `.specs/features/web-lgpd/captures/lgpd-limite.png`)
   - 1200 → "20 minutos"; 61 → "2 minutos"; 60 → "1 minuto"; sem o cabeçalho → "Tente de novo em instantes."
6. IF a exportação falha por outro motivo THEN the SPA SHALL mostrar o toast com o erro, sem baixar nada, e reabilitar o botão

### S2: o usuário pede e cancela a exclusão (P1)

**Acceptance Criteria**

7. WHILE `GET /me/deletion` responde 404 `deletion_not_requested` the SPA SHALL mostrar no cartão as quatro regras, a opção "Apagar também o texto dos meus posts e comentários" desmarcada, o campo "Digite seu apelido (<apelido atual>) para confirmar" e "Pedir exclusão da conta", como em `.specs/features/web-lgpd/captures/lgpd-light.png`
8. WHEN o usuário usa a opção de apagar os textos THEN the SPA SHALL ligá-la ou desligá-la, com `aria-pressed` e a marca como em `.specs/features/web-lgpd/captures/lgpd-apelido-errado.png`
9. WHEN o usuário usa "Pedir exclusão da conta" THEN the SPA SHALL enviar o apelido sem os espaços das pontas e `eraseContent` conforme a opção, sem outra confirmação
10. WHEN a API aceita o pedido THEN the SPA SHALL mostrar o estado agendado e o toast "Exclusão agendada."
11. IF a API responde 422 `nickname_mismatch` THEN the SPA SHALL mostrar "O apelido não confere." sob o campo, manter o que foi digitado e a opção, e não mostrar toast; a frase some quando o campo muda
    - apelido em outra caixa → aceito; campo vazio → "O apelido não confere."
12. WHILE há um pedido the SPA SHALL mostrar "Exclusão agendada", "Sua conta será apagada em <dia> de <mês> de <ano>.", com a data local de `effectiveAt`, "Até lá tudo funciona normalmente." seguido de "Textos e comentários serão apagados." ou "Textos e comentários ficarão como “usuário removido”.", e "Cancelar exclusão", como em `.specs/features/web-lgpd/captures/lgpd-agendada.png`
13. WHEN o usuário usa "Cancelar exclusão" THEN the SPA SHALL cancelar sem perguntar, voltar ao formulário com o campo vazio e a opção desmarcada, e mostrar o toast "Exclusão cancelada."
14. WHILE o pedido ou o cancelamento está em andamento the SPA SHALL desabilitar o botão que o fez
15. IF o pedido ou o cancelamento é recusado THEN the SPA SHALL mostrar o toast do erro e ler o estado de novo
    - `deletion_already_requested` → "A exclusão já foi pedida."; `deletion_in_progress` → "A conta já está sendo apagada."; `deletion_not_requested` → "Não há pedido de exclusão."
16. WHILE o estado do pedido carrega the SPA SHALL mostrar o indicador de carregamento no cartão; IF falha por outro motivo que não o 404 THEN SHALL mostrar o erro com nova tentativa no cartão, sem afetar os outros

### S3: quem teve a conta apagada entende e sai (P1)

**Acceptance Criteria**

17. IF qualquer chamada responde 401 `account_deleted` THEN the SPA SHALL mostrar, no lugar de qualquer rota, uma tela cheia com "Conta excluída", "Os dados desta conta foram apagados do fórum e ela não pode mais ser usada." e o botão "Sair", sem redirecionar ao login
    - aberta em `/`, `/profile` ou `/admin` → a mesma tela; recarregar a página → a mesma tela, sem ciclo de redirecionamento
18. WHEN o usuário usa "Sair" nessa tela THEN the SPA SHALL encerrar a sessão no Keycloak, que leva à tela de login
19. IF uma chamada responde 401 com outro código THEN the SPA SHALL seguir como hoje: um novo login, uma vez

## Out of scope

| Excluded | Why |
| --- | --- |
| Mudanças na API | as rotas já fazem o necessário |
| Retenção de logs e backups e alerta de exclusões pendentes | resposta Q8: ficam para o plano de deploy |
| Aviso da exclusão agendada fora de `/profile` | resposta Q7 |
| Mostrar na tela a origem e a finalidade de cada seção | resposta Q3: ficam só no arquivo |
| Baixar os arquivos dos anexos junto com o JSON | o protótipo não desenha; o arquivo traz os links |
| Aviso por e-mail | adiado no `ROADMAP.md` |
| Contadores e o papel múltiplo no texto de "Atalhos" que a captura mostra | o cartão é do plano `profile`, e este não o muda |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Minutos na frase do limite | calculados do `Retry-After` | a captura diz "20 minutos", que só vale logo depois da terceira exportação | n |
| Textos que o protótipo não desenha | os dos critérios 10, 13 e 15 | seguem o tom das telas que já existem | n |
| Pedido vencido que o job ainda não processou | continua como agendado, e cancelar funciona | é o que a API responde | n |
| Recusas que a tela não prevê (500, rede) | o toast com o `detail`, como no resto do app | AD-082 | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| Resumo da exportação sem ações de moderação | também a linha "Ações de moderação" | y - AD-101 |
| Só o resumo depois de "Baixar meus dados" | o arquivo é baixado no mesmo clique | y - AD-101 |
| Limite de exportações numa caixa no cartão | toast | y - AD-101 |
| "O apelido não confere (nickname_mismatch)." | "O apelido não confere." | y - AD-101 |
| Só a largura de 390 px | coluna única também no desktop | y - AD-101 |
| Nenhuma tela para conta apagada | tela "Conta excluída" | y - AD-101 |
| Botão "Administração" e contadores nos "Atalhos" | como está hoje | y - AD-100 |

## Sources

- `.specs/features/web-lgpd/request.md` - binding - o pedido e as respostas
- `.specs/features/lgpd/plan.md` - binding - o que as rotas fazem
- Protótipo "Fórum universitário — protótipo de design", https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, artboard `Perfil`, pela cópia de `.specs/features/profile/captures/perfil.dc.html`; o artefato continua na versão `1796784142-e6bd` em 2026-12-13 - binding - os cartões (AD-068, AD-094)
- `captures/perfil.dc.html` - binding - estrutura do artboard; `captures/render.mjs` gera os PNGs (390 px, escala 2, página inteira)
- ![Claro](captures/lgpd-light.png) - binding - os dois cartões sem pedido
- ![Escuro](captures/lgpd-dark.png) - binding - o tema escuro
- ![Exportação pronta](captures/lgpd-exportado.png) - binding - o resumo
- ![Limite](captures/lgpd-limite.png) - binding - o texto do limite
- ![Apelido errado](captures/lgpd-apelido-errado.png) - binding - a opção marcada e a recusa
- ![Agendada](captures/lgpd-agendada.png) - binding - o pedido em espera
