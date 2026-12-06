# Pedido: security-hardening

## Mensagens do usuário, na ordem (2026-12-06)

1. "onde poderia ter alguma falha de segurança na API?"
2. A resposta do agente listou cinco pontos (ver "A que a mensagem 3 responde"), e o usuário respondeu:

> - forum-e2e fica só para dev, não para produção
> - 3 ok
> - 4 ok
> - 1 a api só deve aceitar tokens emitidos para ela mesma
> - 5 pensar num limite alto num intervalo curto, para evitar UX ruim

## A que a mensagem 2 responde

Os cinco pontos que o agente levantou, numerados como na resposta:

1. `JwtDecoderConfig` valida só o emissor e a expiração (o comentário diz "no `aud` check in phase 0"): qualquer token do realm `forum` vale. Correção proposta: mapeador de audiência `forum-api` no Keycloak e validação na API.
2. O client `forum-e2e` (`directAccessGrantsEnabled: true`) está no `forum-realm.json`; se o arquivo for importado em produção, o caminho existe lá. Correção proposta: deixá-lo fora do realm de produção, separando o arquivo de realm de desenvolvimento do de produção.
3. `SecurityConfig` termina em `authorize(anyRequest, permitAll)`: `/docs` e `/v3/api-docs` são públicos e uma rota nova fora de `/api/v1` nasce pública. Correção proposta: negar o resto, liberando só `/health`, e desligar `/docs` e `/v3/api-docs` em produção, ou exigir login.
4. Realm de desenvolvimento: `sslRequired: none`, proteção contra força bruta desligada, sem política de senha, usuários `student`, `moderator` e `admin` com senha igual ao nome. Correção proposta: realm de produção com TLS obrigatório, proteção contra força bruta, política de senha e sem usuários de exemplo.
5. O limite de requisições é por `sub` e só vale para as rotas contadas (posts, comentários, votos, denúncias, anexos, exportação); leituras e busca não têm limite.
