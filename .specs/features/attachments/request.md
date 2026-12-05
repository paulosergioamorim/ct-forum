# Request: attachments

User messages, verbatim, in order.

1. "eu acho melhor fazer a fase de imagens, vídeos e anexos antes da lgpd, não?"
2. "url pré-assinada é para o frontend enviar diretamente para o s3, certo? Sem sobrecarregar a API, com um timeout para a URL"
3. "execute o spike"
4. Answer to "1. Onde anexar? (posts primeiro, comentários depois) 2. Quais tipos? (imagens e PDF primeiro, vídeo depois) 3. Anexo de conteúdo removido pela moderação? (fica inacessível, mas retido como evidência por um prazo) 4. Limites? (10 MB por arquivo, 5 por post e uma cota por usuário a definir)":

   "- Comentários são texto puro
   - vídeos devem entrar agora também
   - ok
   - sem conta por usuário"

5. "colocar uma cota por usuário"

Roadmap item (ROADMAP.md, Fase 3): "Imagens, vídeos e anexos em armazenamento de objetos compatível com S3: **RustFS** no `docker-compose` e nos testes (Testcontainers) como simulador; S3 real em produção. O corpo em Markdown não aceita imagens nem HTML (AD-039): mídia entra só como anexo próprio. Cliente AWS SDK v2 com `endpointOverride` e path-style. Validar no RustFS: presigned URL (PUT/GET), multipart e CORS; plano B: Garage ou SeaweedFS (só trocar a imagem). Definir no plano se o upload é direto do cliente (presigned) ou via API."

Spike result: `spike-rustfs.md` in this folder.
