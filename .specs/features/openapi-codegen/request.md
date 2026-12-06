# Pedido: openapi-codegen

## Mensagens do usuário, na ordem (2026-12-05)

1. "quais as alterações necessárias no schema openapi"
2. "como ficaria a mudança num controller e num endpoint, por exemplo"
3. "ah, não tinha @ApiResponse 200 OK?"
4. "pode testar as duas em uma worktree"
5. "remova a worktree e dê sequencia ao plano"

## A que a mensagem 5 responde

O agente propôs uma feature `openapi-codegen` com quatro grupos de correção, deixando a configuração do Kubb para a
`web-foundation`:

1. Bloqueiam a geração: operações sem resposta 2xx; respostas 4xx sem `ProblemDetail`; `ProblemDetail.status` sem tipo.
2. Nomes: `operationId` com sufixo numérico ou genéricos; tags com nome de controller.
3. Tipos imprecisos: campos obrigatórios de requisição que aceitam `null`; campos de resposta anuláveis marcados como
   opcionais (menos `CommentResponse.replies`, omitido quando nulo); valores sem enum (`period`, `status` da fila,
   `value` do voto, `roles`); `limit` sem mínimo nem máximo.
4. Erros mal documentados: o customizer sobrescreve o 403 do controller; `GET /moderation/reports` não declara 403.

E um teste sobre o spec gerado para evitar regressão.

## Medido no teste em worktree (descartada)

- `@ApiResponse(responseCode = "200", ..., useReturnTypeSchema = true)` e `@ResponseStatus(HttpStatus.OK)` recuperam o
  200. O agente recomendou `@ResponseStatus`.
- Substituir no customizer o conteúdo de todo 4xx levou de 59 para 0 as respostas sem `ProblemDetail`.
- Não testados: `operationId`, tags, remoção do `null`, correção do 403, suíte completa, ktlint.
