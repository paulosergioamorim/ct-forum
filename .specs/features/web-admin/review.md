# web-admin: revisão

Revisado: `e8ae323..df232d3`, árvore limpa antes deste arquivo. Data: 2026-12-13.

## Veredito

**Aprovado com ressalvas.** O pedido e os 40 critérios estão implementados, e não encontrei critério com comportamento errado no app. As ressalvas são testes que não falhariam se a regra quebrasse (1), um estado vazio diferente da captura (2) e problemas menores (3 a 5).

## Problemas

### 1. Regras cujo teste passa com a regra errada (médio)

Quebrei cada regra numa cópia de `packages/web` fora do repositório e rodei os testes. Estas quebras passaram:

| Critério | Quebra que passou | Por quê |
| --- | --- | --- |
| 13 | tirar o `disabled` de "Criar categoria", de "Salvar" ou de "Sim, confirmar" | só "Criar curso" é testado (`CoursesScreen.test.tsx`) |
| 14 | tirar `lg:grid-cols-[...]` (volta a uma coluna) ou acrescentar `md:grid` (duas colunas a partir de 768 px) | o teste só procura `lg:grid`, ausência de `grid` e a ordem dos filhos; `/admin/category` não é testada |
| 33 | trocar as cores (vermelho antes de 72 h, amarelo depois) | `adminRules.test.ts` testa o booleano `overdue`; nenhum teste liga `overdue` à cor |
| 32 | tirar a data e a hora do cartão | `localDateTime` é testada sozinha, e nenhum teste da tela olha a data |
| 6 | apontar a seta de voltar de Categorias ou de Exclusões para `/`, ou escondê-la no celular | só a de `/admin/course` é testada, e a visibilidade não |

Sem critério, mas também sem teste: a frase de 429 (`refusals.ts`), que funciona no app.

### 2. "Nenhuma exclusão pendente" não é como na captura (baixo)

O critério 39 pede "como em `exclusoes-vazia.png`". A captura usa a fonte do texto corrido, 20 px, seminegrito. O app usa a mono, 15 px, negrito (o estado vazio comum do `QueryState`). Caixa tracejada, texto e posição conferem. A diferença não está em "Differences from the source": ou se registra, ou se ajusta a tela.

### 3. Falha ao reler os cursos apaga o formulário de categoria (baixo)

`CategoriesScreen.tsx` envolve a lista e o formulário em `QueryState query={courses}`, e o `QueryState` mostra o erro mesmo quando já há dados.

Reprodução (resposta 500 simulada no navegador): digitar o nome em "Nova categoria", a releitura de `/courses` ao voltar para a aba falha, o formulário some. Depois de "Tentar novamente" o campo volta vazio. Na primeira carga com falha o formulário também não aparece, enquanto em `/admin/course` ele continua.

Nenhum critério cobre a falha de carga em `/admin/category`.

### 4. O foco se perde ao abrir e fechar a edição e a pergunta (baixo, fora do spec)

Depois de "Editar", de "Salvar" e de "Confirmar exclusão no Keycloak", `document.activeElement` é o `body`: o botão que tinha o foco sai da tela. Quem usa teclado ou leitor de tela volta ao começo, e o `alertdialog` não é anunciado por foco.

### 5. Nome de curso sem espaços estoura a largura (muito baixo)

Com um curso de 80 letras sem espaço (resposta simulada), o chip leva `main` a 915 px numa tela de 390 px. Nomes longos com espaços e nomes de categoria sem espaços não estouram.

## Observações, não são defeitos

- A partir de 1024 px não há seta de voltar. A resposta Q9 fala em "seta de voltar nas subpáginas"; o critério 6, aprovado, diz "no celular". O item "Admin" do menu lateral leva a `/admin`.
- O `packages/web/CLAUDE.md` exige validação por subagente com o Playwright MCP e, sem ele, manda avisar o usuário. Não havia `review.md` antes deste. O MCP não conectou e usei a biblioteca Playwright, como o pedido desta revisão permitiu. A regra, ao pé da letra, continua pendente de decisão do usuário.

## O pedido, frase a frase

| Pedido | Resultado |
| --- | --- |
| Tela de administração de categorias e cursos | feito |
| `/admin` principal com subpáginas `/category`, `/course`, `/exclusion` | feito |
| Sem excluir categoria | feito |
| `NavLink` para `/admin` só para admin, sexto item no menu lateral e na barra inferior | feito; os seis cabem em 390 px |
| Q5 A: edição no próprio cartão | feito |
| Q6, Q7: descrição, cursos permitidos, slug à mão | feito |
| Q8 B, Q12: duas colunas só em categorias e cursos, a partir de 1024 px | feito; conferido em 1280, 1024 e 1023 |
| Q9: só links, sem contadores, seta nas subpáginas | feito (ver observação sobre o desktop) |
| Q10, Q13: exclusões nesta feature, confirmação no cartão | feito |
| "implemente o plano por completo" | 40 critérios, AD-100 e ROADMAP presentes |

## Regras e testes

"Falha" quer dizer que o teste falhou quando quebrei a regra.

| Critérios | Teste | Falharia? |
| --- | --- | --- |
| 1, 2 | `AppShell.test.tsx` | falha |
| 3 | `router.test.tsx` | falha |
| 4 | `router.test.tsx` | falha na ordem dos links |
| 5 | `CoursesScreen.test.tsx` | falha |
| 6 | `router.test.tsx` | parcial (problema 1) |
| 7, 8, 10 | `CoursesScreen.test.tsx`, `courseForm.test.ts` | falha |
| 9, 11, 12 | `courseForm.test.ts`, `CoursesScreen.test.tsx` | lidos: cobrem os limites, o erro, o carregamento e o vazio (só o texto vazio de categorias e exclusões foi quebrado) |
| 13 | `CoursesScreen.test.tsx` | parcial (problema 1) |
| 14 | `CoursesScreen.test.tsx` | só na ordem dos filhos (problema 1) |
| 15, 16, 18 | `CoursesScreen.test.tsx` | falha |
| 17, 30 | telas | lidos: conferem que nada é enviado |
| 19, 20, 21, 22 | `CategoriesScreen.test.tsx`, `adminRules.test.ts` | falha |
| 23, 24, 25, 26 | `categoryForm.test.ts`, `CategoriesScreen.test.tsx` | lidos: cobrem os exemplos do plano e os dois códigos |
| 27, 28, 29, 31 | `CategoriesScreen.test.tsx` | falha |
| 32 | `DeletionsScreen.test.tsx`, `adminRules.test.ts` | falha na ordem; não na data |
| 33 | `adminRules.test.ts` | falha no limite de 72 h; não na cor |
| 34, 35, 36, 37, 38, 39 | `DeletionsScreen.test.tsx` | falha |
| 40 | `DeletionsScreen.test.tsx` | lido: confere o erro e "Tentar novamente" |

## Como verifiquei

- Na cópia: `tsc`, `fallow architecture`, `vitest` (75 arquivos, 565 testes) e `vite build` passaram. No repositório: `biome ci` passou. Não rodei o `pnpm check` inteiro nem o e2e.
- Navegador: **biblioteca Playwright** com o Chromium 1255, não o MCP. Scripts e imagens em `/home/paulosergio/.claude/jobs/e18aa33d/tmp/review/`.
- Capturas comparadas em 390 px, escala 2: exclusões (claro, escuro, confirmando, confirmada, vazia), categorias (claro, escuro, erro) e cursos (claro, erro). Fora as diferenças já registradas no plano e o problema 2, conferem, salvo pequenas variações de fonte e espaçamento.
- **Respostas simuladas no navegador**: os cursos, categorias e exclusões das capturas, o 204 da confirmação, carregamento, vazio, 500, 429 e nomes longos.
- **API real**: `student` e `moderator` sem o item "Admin", com 403 nas quatro rotas e nenhuma chamada a elas; nomes repetidos (409); confirmação de um `sub` inexistente (404, toast e releitura); criar e renomear curso; criar categoria, abrir a todos com descrição vazia, nome repetido e cancelar.

### O que ficou no banco descartável

- Curso "Revisao B 34909" e categoria "Revisao 34909" (slug `revisao-34909`). A API não tem rota para excluí-los.
- Enviei sem querer uma confirmação real para o `sub` `0192f3a0-...-aa17`, que esperava que não existisse. Ele já estava confirmado antes da minha sessão (14:50:01 UTC), a API respondeu 204 e o registro não mudou (conferido por consulta somente leitura).
