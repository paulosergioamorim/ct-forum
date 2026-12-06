# CT Forum

Fórum universitário (estilo Reddit). API em Spring Boot + Kotlin como Resource Server OAuth2; autenticação no Keycloak (OIDC); SPA React + Vite (Fase 4). Plano completo em [ROADMAP.md](ROADMAP.md).

## Estrutura

```
packages/
├── api/     # Spring Boot + Kotlin (Gradle KTS), Resource Server
└── infra/   # docker-compose (Postgres, Keycloak, Mailpit, RustFS) e realm do Keycloak
.specs/      # decisões (STATE.md) e planos por feature
ROADMAP.md
```

## Pré-requisitos

Docker com Compose e um JDK para rodar o Gradle (o toolchain Java 26 é baixado automaticamente).

## Comandos principais

Subir a infraestrutura local (Postgres, Keycloak em `:8180`, Mailpit em `:8025`, armazenamento de objetos RustFS em `:9000`):

```bash
docker compose -f packages/infra/docker-compose.yml up -d
```

Na pasta `packages/api`:

```bash
./gradlew bootRun            # sobe a API em http://localhost:8080
./gradlew build              # compila, roda testes (Testcontainers) e lint
./gradlew test               # só os testes
./gradlew test --tests '*MeControllerTest'   # um teste
./gradlew ktlintFormat       # corrige o estilo
./gradlew updateOpenApi      # regenera openapi.json (commitar o resultado)
```

## Endereços locais

| O quê | URL |
| --- | --- |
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
| `STORAGE_REGION` | `us-east-1` |
| `STORAGE_BUCKET` | `forum-attachments` |
| `STORAGE_ACCESS_KEY` / `STORAGE_SECRET_KEY` | `forum` / `forum-secret` |
| `STORAGE_PATH_STYLE` | `true` |
| `KEYCLOAK_ADMIN_CLIENT_ID` / `KEYCLOAK_ADMIN_CLIENT_SECRET` | `forum-account` / `forum-account-secret` (somente dev) |

O client `forum-account` apaga no Keycloak o usuário de uma conta excluída: é confidencial, sem fluxo de login, e sua conta de serviço tem só o papel `manage-users` do client `realm-management`. A API o chama no mesmo Keycloak de `KEYCLOAK_ISSUER_URI`. O realm de desenvolvimento só é importado quando ainda não existe: num ambiente já criado, adicione o client no admin do Keycloak (Client authentication e Service accounts roles ligados, os demais fluxos desligados, o secret acima, o client scope `kc-admin-api` como Default, sem o qual o Keycloak 26.8 recusa o token na API de administração, e o papel `realm-management` / `manage-users` na conta de serviço) ou rode `docker compose -f packages/infra/docker-compose.yml down -v`, que apaga todos os dados. Enquanto a API não conseguir apagar o usuário, o pedido fica guardado, o token continua recusado e ela tenta de novo a cada hora. Fora de desenvolvimento, use um secret próprio.

O bucket é de um único banco de dados: a limpeza horária apaga os objetos sob `attachments/` com mais de 24 horas que o banco não conhece. Não aponte dois ambientes para o mesmo bucket.

## Licença

[MIT](LICENSE).
