# web-admin

**Approved**: 2026-12-13 - user: "plano aprovado, implemente o plano por completo"
**Settled mid-build:** none
**Review:** sent at 42c3c84
**Fix pass:** done - testes dos critérios 6, 13, 14, 32 e 33; estado vazio das exclusões como na captura; falha ao reler os cursos não apaga o formulário de categoria; nome sem espaços quebra a linha. Foco após abrir e fechar edição (achado 4) não mudou: fora do spec

## Problem

A API já deixa um `ADMIN` criar e editar categorias e cursos e confirmar as contas apagadas que ainda existem no Keycloak, mas a SPA não tem nada disso: `/admin` mostra um placeholder "Em construção" e nenhuma tela leva até lá. Quem administra o fórum precisa usar o Scalar, escrevendo JSON e copiando UUIDs de curso à mão. O pedido não traz números sobre esse custo.

Quando isto for entregue, um `ADMIN` abre "Admin" na navegação e cria, edita e confirma tudo isso pela própria SPA.

## Shape

Reusa as rotas da API que já existem (nenhuma muda), o cliente gerado do Kubb, `RoleGuard`, `QueryState`, `notify`, os formulários com React Hook Form sobre os esquemas gerados e `relativeTime`. As regras que mudam o que se vê (quem vê o item "Admin", o texto de acesso de uma categoria, a cor de uma exclusão pendente, o que o formulário envia) ficam em módulos puros de `features/`, testados pelo Vitest sem navegador.

1. o `ADMIN` usa o item "Admin" -> `layouts/AppShell` (exists) - mostra o item só quando `getMe` responde o papel `ADMIN`
2. `router` (exists) - protege `/admin` e as três subpáginas com `RoleGuard` e `ROUTE_ROLES` de `features/auth` (exists)
3. `features/admin` (new) - telas, formulários e regras das quatro páginas; lê os cursos e as categorias e envia criação, edição e confirmação
4. `api` (exists) - chama `/api/v1/courses`, `/api/v1/categories` e `/api/v1/admin/account-deletions`
5. out: a lista é buscada de novo e `notify` de `lib` (exists) mostra o resultado em toast

```mermaid
sequenceDiagram
    participant S as AppShell
    participant R as router
    participant G as features/auth
    participant A as features/admin
    participant L as lib
    participant P as API
    S->>R: 1. "Admin"
    R->>G: 2. quem pode
    G->>A: 2. só ADMIN
    A->>P: 3, 4. lista, cria, edita ou confirma
    P-->>A: resposta ou ProblemDetail
    A->>L: 5. notify
    A-->>S: 5. lista atualizada e toast
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nada muda de significado |
| stored data | nothing to migrate; a tela escreve pelas rotas que já existem |
| readers | o feed, a busca, o formulário de post e o editor de perfil passam a mostrar as categorias e os cursos criados ou renomeados aqui, pelas mesmas consultas `listCategories` e `listCourses` |
| documentos | `ROADMAP.md`, Fase 4: a confirmação de exclusão pelo admin passa a constar como feita aqui; LGPD no front fica com exportar, pedir e cancelar |

```mermaid
erDiagram
    CATEGORY }o--o{ COURSE : "restringe"
    ACCOUNT_DELETION
```

New: nothing.

## Surface

Rotas da SPA. As rotas da API não mudam.

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `/admin` | - | links para as subpáginas | tela 403 para quem não é ADMIN | `ADMIN` |
| `/admin/category` | - | lista, criação e edição de categorias | tela 403 para quem não é ADMIN | `ADMIN` |
| `/admin/course` | - | lista, criação e renomeação de cursos | tela 403 para quem não é ADMIN | `ADMIN` |
| `/admin/exclusion` | - | exclusões pendentes e confirmação | tela 403 para quem não é ADMIN | `ADMIN` |

## Landing

None - só frontend: nenhum esquema, contrato ou dependência nova, e os quatro endereços da SPA podem ser renomeados sem custo fora dela.

## Criteria

### S1: o admin chega à área e cria um curso (P1)

Um `ADMIN` vai da navegação até a lista de cursos e acrescenta um.

**Acceptance Criteria**

1. WHILE `getMe` responde o papel `ADMIN` the SPA SHALL mostrar o item "Admin", depois de "Perfil", no menu lateral e na barra inferior, ativo em `/admin` e nas subpáginas
2. IF `getMe` não responde o papel `ADMIN` THEN the SPA SHALL não mostrar o item "Admin"
   - `STUDENT` → sem item; `STUDENT` e `MODERATOR` → sem item; `ADMIN` → com item
3. IF quem não é `ADMIN` abre `/admin`, `/admin/category`, `/admin/course` ou `/admin/exclusion` THEN the SPA SHALL mostrar a tela "só para administradores" sem chamar as rotas da área
4. WHEN o admin usa "Admin" THEN the SPA SHALL mostrar em `/admin` o título "Admin" e um cartão com os links "Exclusões", "Categorias" e "Cursos", sem contadores
5. WHEN o admin abre `/admin/course` THEN the SPA SHALL listar os cursos na ordem que a API responde, como em `.specs/features/web-admin/captures/cursos-light.png` sem as abas
6. WHEN o admin usa a seta de voltar de uma subpágina no celular THEN the SPA SHALL mostrar `/admin`
7. WHEN o admin preenche "Novo curso" e usa "Criar curso" THEN the SPA SHALL criar o curso, limpar o campo, mostrar o curso na lista e o toast "Curso criado"
8. IF o nome do curso, sem os espaços das pontas, está vazio THEN the SPA SHALL mostrar "O nome do curso não pode ficar vazio." sob o campo e não enviar
   - "" → recusa; "   " → recusa
9. IF o nome do curso tem de 1 a 2 ou mais de 80 caracteres sem os espaços das pontas THEN the SPA SHALL mostrar "O nome do curso precisa de 3 a 80 caracteres." sob o campo e não enviar
   - "ab" → recusa; "abc" → envia; 80 → envia; 81 → recusa
10. IF a API responde 409 `course_name_taken` THEN the SPA SHALL mostrar o toast "Já existe um curso com esse nome (course_name_taken)." e manter o que foi digitado (`.specs/features/web-admin/captures/cursos-erro.png` para o texto)
11. IF a lista não carrega THEN the SPA SHALL mostrar no lugar dela o erro com nova tentativa do `QueryState`; WHILE carrega SHALL mostrar o indicador de carregamento
12. IF a API responde sem nenhum curso THEN the SPA SHALL mostrar "Nenhum curso" e manter o formulário
13. WHILE um envio desta área está em andamento the SPA SHALL desabilitar o botão que o fez
14. WHILE a janela tem 1024 px ou mais the SPA SHALL mostrar `/admin/course` e `/admin/category` com a lista à esquerda e o formulário de criação à direita; abaixo disso, o formulário fica sob a lista; `/admin` e `/admin/exclusion` têm uma coluna em qualquer largura

### S2: o admin renomeia um curso (P1)

**Acceptance Criteria**

15. WHEN o admin usa "Editar" num curso THEN the SPA SHALL transformar o cartão em um campo com o nome atual e os botões "Cancelar" e "Salvar", fechando sem salvar qualquer outro que estivesse aberto
16. WHEN o admin usa "Salvar" com um nome de 3 a 80 caracteres THEN the SPA SHALL renomear o curso, fechar a edição, atualizar a lista e mostrar o toast "Curso salvo"
17. WHEN o admin usa "Cancelar" THEN the SPA SHALL fechar a edição sem enviar nem perguntar, com o nome anterior
18. IF a renomeação é recusada THEN the SPA SHALL manter a edição aberta; os nomes inválidos e o nome repetido mostram o mesmo que os critérios 8, 9 e 10

### S3: o admin cria uma categoria (P1)

**Acceptance Criteria**

19. WHEN o admin abre `/admin/category` THEN the SPA SHALL listar as categorias na ordem da API, cada uma com nome, slug e acesso, como em `.specs/features/web-admin/captures/categorias-light.png` e `categorias-dark.png` sem as abas
20. The SPA SHALL escrever o acesso como "Aberta a todos os cursos" quando a categoria não tem curso permitido, e senão como "Só " seguido dos nomes na ordem da lista de cursos
    - nenhum → "Aberta a todos os cursos"; um → "Só Física"; dois → "Só Engenharia Elétrica e Física"; três → "Só Arquitetura, Engenharia Elétrica e Física"
21. WHEN o admin preenche "Nova categoria" (nome, slug, descrição, cursos) e usa "Criar categoria" THEN the SPA SHALL criar a categoria, limpar o formulário, mostrar a categoria na lista e o toast "Categoria criada"
22. The formulário de categoria SHALL oferecer um chip por curso, na ordem da API, que liga e desliga; nenhum ligado cria a categoria aberta a todos
23. IF o nome, sem os espaços das pontas, não tem de 3 a 60 caracteres THEN the SPA SHALL mostrar "O nome precisa de 3 a 60 caracteres." sob o campo e não enviar
24. IF o slug não tem de 3 a 60 caracteres em minúsculas, números e hífens entre eles THEN the SPA SHALL mostrar "Slug: 3 a 60, minúsculas, números e hífens (ex.: lab-fisica)." sob o campo e não enviar
    - "lab-fisica" → envia; "Lab" → recusa; "lab--fisica" → recusa; "-lab" → recusa; "ab" → recusa
25. IF a descrição tem mais de 300 caracteres sem os espaços das pontas THEN the SPA SHALL mostrar "A descrição tem no máximo 300 caracteres." sob o campo e não enviar; a descrição vazia é aceita
26. IF a API responde 409 `category_name_taken` ou `category_slug_taken` THEN the SPA SHALL mostrar o toast "Já existe uma categoria com esse nome ou slug (<code>)." com o código recebido e manter o que foi digitado (`.specs/features/web-admin/captures/categorias-erro.png` para o texto)
27. IF a API responde sem nenhuma categoria THEN the SPA SHALL mostrar "Nenhuma categoria" e manter o formulário

### S4: o admin edita uma categoria (P1)

**Acceptance Criteria**

28. WHEN o admin usa "Editar" numa categoria THEN the SPA SHALL transformar o cartão no formulário preenchido com nome, descrição e cursos atuais, o slug só para leitura, e os botões "Cancelar" e "Salvar", fechando sem salvar qualquer outro que estivesse aberto
29. WHEN o admin usa "Salvar" THEN the SPA SHALL enviar nome, descrição e a lista de cursos ligados, fechar a edição, atualizar a lista e mostrar o toast "Categoria salva"
    - todos os chips desligados → envia `[]` e a categoria fica aberta; descrição apagada → envia "" e a descrição fica vazia
30. WHEN o admin usa "Cancelar" THEN the SPA SHALL fechar a edição sem enviar nem perguntar
31. IF a edição é recusada THEN the SPA SHALL mantê-la aberta, com as mesmas mensagens dos critérios 23, 25 e 26

### S5: o admin confirma uma exclusão no Keycloak (P1)

**Acceptance Criteria**

32. WHEN o admin abre `/admin/exclusion` THEN the SPA SHALL mostrar o aviso "Como funciona" e um cartão por exclusão pendente, na ordem da API, com o tempo de espera, a data e a hora locais, o `sub` e o link, como em `.specs/features/web-admin/captures/exclusoes-light.png` e `exclusoes-dark.png` sem as abas
33. The SPA SHALL escrever a faixa de cada cartão como "apagada na API " seguido do tempo como o feed o escreve, em vermelho a partir de 72 horas completas e em amarelo antes
    - 3 horas → "há 3 h", amarela; 71 h 59 min → "há 2 dias", amarela; 72 h → "há 3 dias", vermelha
34. WHEN o admin usa "Abrir no console" THEN the SPA SHALL abrir em outra aba o `consoleUrl` que a API respondeu para aquele usuário
35. WHEN o admin usa "Confirmar exclusão no Keycloak" THEN the SPA SHALL mostrar a pergunta dentro do cartão com "Voltar" e "Sim, confirmar", como em `.specs/features/web-admin/captures/exclusoes-confirmando.png`, fechando qualquer outra pergunta aberta
36. WHEN o admin usa "Voltar" THEN the SPA SHALL fechar a pergunta sem enviar
37. WHEN o admin usa "Sim, confirmar" THEN the SPA SHALL confirmar na API, tirar o cartão da lista e mostrar o toast "Confirmado. Em 24 horas a API apaga o que restar e encerra o registro." (`.specs/features/web-admin/captures/exclusoes-confirmada.png` para o texto)
38. IF a confirmação é recusada (404 `deletion_not_requested` ou 409 `deletion_not_erased`) THEN the SPA SHALL mostrar o toast do erro e buscar a lista de novo
39. IF não há exclusão pendente THEN the SPA SHALL mostrar "Nenhuma exclusão pendente", como em `.specs/features/web-admin/captures/exclusoes-vazia.png`
40. IF a lista de exclusões não carrega THEN the SPA SHALL mostrar no lugar dela o erro com nova tentativa do `QueryState`

## Out of scope

| Excluded | Why |
| --- | --- |
| Excluir categoria ou curso | o usuário deixou para o futuro; a API não tem a rota |
| Mudar o slug | a API não aceita |
| Sugerir o slug a partir do nome | o usuário escolheu digitar à mão |
| Contadores em `/admin` e nos links | o usuário: por enquanto, não |
| Exportar, pedir e cancelar a exclusão da própria conta | plano das telas de LGPD |
| Banir e desbanir usuários | não é pedido aqui |
| Carregar no banco local os dados de exemplo do protótipo | o usuário não precisa deles |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Textos que o protótipo não desenha | "Curso criado", "Curso salvo", "Categoria criada", "Categoria salva", "Nenhum curso", "Nenhuma categoria", "Editar", "Salvar", "Cancelar", e as frases dos critérios 9 e 25 | seguem o tom das telas que já existem | n |
| Recusas que a tela não prevê (403 `user_banned`, 429, falha de rede) | o toast que o projeto já mostra para cada uma | AD-082 | n |
| Ícone do item "Admin" | escolhido na construção, no traço dos outros | o protótipo não desenha o item | n |
| Onde o admin fica depois de criar | na mesma página, com o formulário limpo | como no protótipo | n |
| "Admin" em seis itens na barra de 390 px | os seis na mesma linha, sem rolagem | resposta Q11 | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| Uma tela com as abas "Exclusões", "Categorias" e "Cursos" | `/admin` com três links e uma subpágina para cada, com o nome da aba como título | y - AD-100 |
| "Exclusões (2)" com a contagem | "Exclusões" sem número | y - AD-100 |
| Seta "Voltar ao perfil" | seta das subpáginas volta para `/admin`; `/admin` não tem seta | y - AD-100 |
| Sem barra inferior | a barra inferior continua, com o item "Admin" | y - AD-100 |
| Botão "Administração" nos "Atalhos" do perfil | nada; o caminho é o item "Admin" | y - AD-100 |
| Categorias e cursos sem edição | "Editar" em cada cartão | y - AD-100 |
| Formulário de categoria só com nome e slug | também descrição e cursos permitidos | y - AD-100 |
| Só a largura de 390 px | duas colunas a partir de 1024 px nas duas páginas com formulário | y - AD-100 |
| Faixas "4 dias" vermelha e "1 dia" amarela | vermelha a partir de 72 horas, amarela antes | y - AD-100 |
| Recusas e "Confirmado." em faixas dentro da página | toasts; só o erro de um campo fica sob ele | y - AD-082 |

## Sources

- `.specs/features/web-admin/request.md` - binding - o pedido e as respostas
- Protótipo "Fórum universitário — protótipo de design", https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, artboards `Admin` e `Perfil`, versão `1796784142-e6bd`, lido em 2026-12-13 - binding - a área de administração (AD-068)
- `captures/admin.dc.html` - binding - estrutura do artboard; `captures/render.mjs` gera os PNGs (390 px, escala 2)
- ![Exclusões, claro](captures/exclusoes-light.png) - binding - as pendentes
- ![Exclusões, escuro](captures/exclusoes-dark.png) - binding - o tema escuro
- ![Confirmando](captures/exclusoes-confirmando.png) - binding - a pergunta no cartão
- ![Confirmada](captures/exclusoes-confirmada.png) - binding - o texto da confirmação
- ![Sem pendentes](captures/exclusoes-vazia.png) - binding - o estado vazio
- ![Categorias, claro](captures/categorias-light.png) - binding - lista e criação
- ![Categorias, escuro](captures/categorias-dark.png) - binding - o tema escuro
- ![Categoria repetida](captures/categorias-erro.png) - binding - o texto da recusa
- ![Cursos](captures/cursos-light.png) - binding - lista e criação
- ![Curso repetido](captures/cursos-erro.png) - binding - o texto da recusa
