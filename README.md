# CT Forum

Fórum universitário (estilo Reddit). API em Spring Boot + Kotlin como Resource Server OAuth2; autenticação no Keycloak (OIDC); SPA React + Vite em `packages/web`. Plano completo em [ROADMAP.md](ROADMAP.md).

## Estrutura

```
packages/
├── api/     # Spring Boot + Kotlin (Gradle KTS), Resource Server
├── web/     # SPA React + Vite (pnpm), cliente gerado do openapi.json
└── infra/   # docker-compose (Postgres, Keycloak, Mailpit, RustFS) e realm do Keycloak
.specs/      # decisões (STATE.md) e planos por feature
ROADMAP.md
```

## Pré-requisitos

Docker com Compose, um JDK para rodar o Gradle (o toolchain Java 26 é baixado automaticamente) e, para a SPA, Node 22.22 ou mais novo com pnpm.

## Comandos principais

Subir a infraestrutura local (Postgres, Keycloak em `:8180`, Mailpit em `:8025`, armazenamento de objetos RustFS em `:9000`):

```bash
docker compose -f packages/infra/docker-compose.yml up -d
```

Para rodar também a API e a SPA em contêineres, em http://localhost:5173, use o perfil `full` (pare o `pnpm dev` antes, que usa a mesma porta; a API só responde por essa porta):

```bash
docker compose -f packages/infra/docker-compose.yml --profile full up -d --build
```

Na pasta `packages/api`:

```bash
./gradlew bootRun            # sobe a API em http://localhost:8080
./gradlew build              # compila, roda testes (Testcontainers) e lint, e regenera openapi.json
./gradlew test               # só os testes
./gradlew test --tests '*MeControllerTest'   # um teste
./gradlew ktlintFormat       # corrige o estilo
./gradlew test --tests '*ApiContractTest'    # regenera openapi.json (commitar o resultado) e exercita a API por ele
```

Na pasta `packages/web` (guia em [packages/web/AGENTS.md](packages/web/AGENTS.md)):

```bash
pnpm install --frozen-lockfile
pnpm dev                     # SPA em http://localhost:5173, chama a API em VITE_BACKEND_URL (http://localhost:8080 em dev)
pnpm check                   # gera o cliente, biome, tsc, testes e build (o que o CI roda)
```

### Variáveis de ambiente em produção

O SPA e a API podem ficar em origens diferentes, sem proxy reverso:

- **Build do web** (`vite build`; o valor fica gravado no bundle): `VITE_BACKEND_URL` com o host da API, sem `/api` (ex.: `https://api.forum.uni.edu.br`), e `VITE_OIDC_AUTHORITY` com a URL do realm. Sem elas, a página abre em branco com o erro no console.
- **API**: `FORUM_CORS_ALLOWED_ORIGINS` com as origens exatas do SPA, separadas por vírgula (ex.: `https://forum.uni.edu.br`). Vazia, nenhum navegador de outra origem consegue chamar a API. O `bootRun` já libera `http://localhost:5173`.
- Keycloak: o client `forum-web` precisa da origem do SPA em `redirectUris` e `webOrigins`; o bucket de anexos, em `packages/infra/rustfs/cors.json`.

## Endereços locais

| O quê | URL |
| --- | --- |
| SPA | http://localhost:5173 |
| Documentação (Scalar) | http://localhost:8080/docs |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Health | http://localhost:8080/health |
| Keycloak | http://localhost:8180 (admin / admin) |
| Mailpit (e-mails de dev) | http://localhost:8025 |

O Keycloak guarda seus dados no banco `keycloak` do mesmo Postgres (o banco da API é o `forum`), então o estado sobrevive à recriação dos containers; `down -v` apaga tudo.

Usuários de desenvolvimento do realm `forum` (somente dev; login e senha iguais): `student`, `moderator`, `admin`.

## Trocar portas

Cada porta tem um padrão e pode ser sobrescrita por variável de ambiente.

Infraestrutura (variáveis lidas pelo `docker compose`):

| Variável | Padrão |
| --- | --- |
| `POSTGRES_PORT` | `5432` |
| `KEYCLOAK_PORT` | `8180` |
| `MAILPIT_UI_PORT` / `MAILPIT_SMTP_PORT` | `8025` / `1025` |
| `STORAGE_PORT` | `9000` (a API precisa de `STORAGE_ENDPOINT` na mesma porta) |

```bash
KEYCLOAK_PORT=9180 POSTGRES_PORT=5433 STORAGE_PORT=9100 docker compose -f packages/infra/docker-compose.yml up -d
```

API: use `SERVER_PORT` (e aponte a API para as portas novas):

```bash
SERVER_PORT=9090 \
KEYCLOAK_ISSUER_URI=http://localhost:9180/realms/forum \
DB_URL=jdbc:postgresql://localhost:5433/forum \
STORAGE_ENDPOINT=http://localhost:9100 \
./gradlew bootRun
```

Se mudar a porta da API, o login pelo `/docs` só funciona depois de incluir `http://localhost:9090/*` em `redirectUris` e `webOrigins` do client `forum-web` (em `packages/infra/keycloak/forum-realm.json`; o realm só é importado quando ainda não existe: ajuste no admin do Keycloak, ou rode `docker compose -f packages/infra/docker-compose.yml down -v` para apagar o volume do Postgres e reimportar). O servidor mostrado no Scalar vem do `openapi.json` e continua `http://localhost:8080`: troque-o no campo "Server" da página.

## Configuração da API

| Variável | Padrão |
| --- | --- |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8180/realms/forum` |
| `DB_URL` | `jdbc:postgresql://localhost:5432/forum` |
| `DB_USERNAME` / `DB_PASSWORD` | `forum` / `forum` |
| `STORAGE_ENDPOINT` | `http://localhost:9000` |
| `STORAGE_PUBLIC_ENDPOINT` | o mesmo de `STORAGE_ENDPOINT` (endereço que vai nas URLs assinadas) |
| `STORAGE_REGION` | `us-east-1` |
| `STORAGE_BUCKET` | `forum-attachments` |
| `STORAGE_ACCESS_KEY` / `STORAGE_SECRET_KEY` | `forum` / `forum-secret` |
| `STORAGE_PATH_STYLE` | `true` |
| `FORUM_DOCS_ENABLED` | `false` (`bootRun` liga) |

O bucket é de um único banco de dados: a limpeza horária apaga os objetos sob `attachments/` com mais de 24 horas que o banco não conhece. Não aponte dois ambientes para o mesmo bucket.

## Segurança e produção

- **Token só para a API.** A API recusa (401) todo token que não tenha `forum-api` em `aud`. No realm de desenvolvimento, os clients `forum-web` e `forum-e2e` têm um mapeador `forum-api-audience` que põe esse valor no token. Depois de atualizar o repositório, um Keycloak de desenvolvimento que já importou o realm precisa ser reimportado (`docker compose -f packages/infra/docker-compose.yml down -v`, que apaga também os dados da API) ou receber o mesmo mapeador à mão no console; os tokens antigos deixam de valer e todo mundo entra de novo. Outro nome de audiência: `FORUM_SECURITY_AUDIENCE`.
- **Nada público além do `/health`.** `/docs` e `/v3/api-docs` só existem com `FORUM_DOCS_ENABLED=true` (padrão `false`; `bootRun` e os testes ligam). Qualquer outra rota sem token responde 401.
- **Limites.** Leituras: 120 seguidas e uma a mais a cada 250 ms; busca: 30 e uma a cada 500 ms; moderação e administração não têm limite. O limite por IP fica no proxy (Fase 4).
- **Realm de produção.** Importe `packages/infra/keycloak/forum-realm.prod.json` no lugar do de desenvolvimento: sem o client `forum-e2e` (login direto por usuário e senha, só para testes), sem usuários de exemplo, TLS exigido para endereços externos, bloqueio por tentativas de senha e política de senha (mínimo de 10 caracteres). Antes de usar, troque o endereço de exemplo `https://forum.example.edu.br` em `redirectUris` e `webOrigins` do client `forum-web` e configure o e-mail (SMTP) do realm, que o arquivo não traz.

## Exclusão de contas

Quando alguém pede a exclusão da conta, a API apaga os dados 7 dias depois (até lá o pedido pode ser cancelado). O usuário no Keycloak é apagado **à mão**: a API só tem permissão de leitura no Keycloak. Quando apaga uma conta, a API envia um e-mail aos administradores, com o link da tela **Exclusões** (`/admin/exclusion`) e sem identificar ninguém. É um e-mail por conta, sem lembrete, e não pode ser desligado em Configurações.

Recebem o e-mail os membros ativos do grupo `admins` do Keycloak, que dá o papel `ADMIN`. Para tornar alguém administrador, ponha a pessoa **nesse grupo**: quem recebe o papel direto, ou está num subgrupo, é administrador mas não é avisado. Se o servidor de e-mail recusar o endereço de um deles, os outros recebem e o log registra a recusa. Se o envio falhar, ou se o grupo estiver vazio, a API tenta até 10 vezes, com pelo menos um minuto entre elas; depois disso só a tela Exclusões mostra a conta.

Quem tem o papel `ADMIN` no fórum faz, pela tela Exclusões ou pelo `/docs`:

1. `GET /api/v1/admin/account-deletions` lista as contas já apagadas na API cujo usuário ainda falta apagar, da que espera há mais tempo para a mais nova, com o `sub`, a data (`erasedAt`) e o endereço do usuário no console do Keycloak (`consoleUrl`).
2. Abra o `consoleUrl`, entre no console como administrador do Keycloak (realm `master`) e apague o usuário (menu `Action`, `Delete`). **Apague só os que estão na lista**: antes dos 7 dias a pessoa ainda pode cancelar o pedido, e o Keycloak não sabe disso.
3. `POST /api/v1/admin/account-deletions/{sub}/confirmation` confirma a exclusão (`204`; repetir não muda nada). 24 horas depois a API apaga mais uma vez o que tenha sobrado e descarta o pedido.

A confirmação não pode ser desfeita, e a API não tem como conferi-la. Se confirmar sem ter apagado o usuário no Keycloak, depois que o pedido for descartado a pessoa volta a entrar e ganha um perfil novo. O token da conta continua recusado enquanto o pedido existir.

## Licença

[MIT](LICENSE).
