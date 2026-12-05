# Spike: compatibilidade do RustFS com S3

Data: 2026-12-05. Código descartável, fora do repositório.

**Resultado: o RustFS serve para o que o plano de anexos precisa.** As 29 verificações passaram (mais uma só informativa: sem regra no bucket, o preflight não concede origem). O plano B (Garage, SeaweedFS) não é necessário.

## Ambiente

- Imagem `rustfs/rustfs:1.0.7` (`sha256:69bd3c4d8d79b74723bfd68c9fbd9085155d4d4b44a5a136d87502f3075cc68c`), um nó, `RUSTFS_ACCESS_KEY` e `RUSTFS_SECRET_KEY`, porta 9000.
- AWS SDK for Java v2 `2.60.0` (`s3`), `endpointOverride`, path-style, região `us-east-1`, Kotlin sobre Java 26.
- Cliente do navegador simulado por requisições HTTP.

## O que passou

| Área | Verificado |
| --- | --- |
| URL assinada | `PUT` e `GET` sem credencial no cliente; anônimo recebe 403; chave adulterada 403; URL expirada 403 |
| Prazo | um envio iniciado antes de expirar termina com 200 depois |
| Assinatura do `PUT` | corpo maior ou menor que o `Content-Length` assinado: 403; outro `Content-Type`: 403 |
| Sobrescrita | a mesma URL, reutilizada, sobrescreve; com `If-None-Match: *` assinado o segundo `PUT` recebe 412, e sem o cabeçalho, 403 |
| Concorrência | 10 rodadas de 20 `PUT` simultâneos com `If-None-Match: *`: um vencedor em cada |
| Conferência | `HeadObject` (tamanho e tipo), `GET` com `Range`, `CopyObject`, listagem por prefixo, exclusão |
| Download | `GET` assinado força `Content-Disposition: attachment` |
| Multipart | partes por URL assinada (5 MiB + resto) e `abort` sem sobra |
| `POST` com policy | dentro da faixa 204; acima 400 `EntityTooLarge`; outra chave 400; expirada 403 |
| CORS | `PutBucketCors` aceito; preflight da origem permitida 200; outra origem 403; `ETag` exposto no `PUT` |
| Lifecycle | regra de expiração por prefixo aceita |

## O que não foi verificado

- CORS em um navegador real (não há front).
- A expiração por lifecycle acontecendo (o prazo mínimo é de 1 dia).
- Testcontainers, reinício e persistência, mais de um nó.
- S3 real: rodar o mesmo roteiro antes de ir para produção.
- Suporte do SDK Java a `POST` com policy: no spike a policy foi assinada à mão (SigV4).

## Consequências para o plano

1. Upload por `PUT` assinado com `Content-Length`, `Content-Type` e `If-None-Match: *`. Resolve tamanho, tipo declarado e sobrescrita sem copiar o objeto para outra chave. O front precisa enviar `If-None-Match`, e o CORS precisa permitir esse cabeçalho.
2. `If-None-Match` não impede recriar um objeto apagado: se a confirmação recusar e apagar o arquivo, a URL ainda vale até expirar. Cada tentativa usa uma chave nova, e a limpeza de órfãos cobre o resto.
3. O tipo real continua sendo conferido na confirmação (`Range` nos primeiros bytes): o `Content-Type` assinado só prende o que o cliente declarou.
4. O prazo da URL não limita a duração do envio.
5. `POST` com policy funciona, mas não é necessário com o item 1.
6. Fixar a versão da imagem no `docker-compose` e nos testes, não usar `latest`.
