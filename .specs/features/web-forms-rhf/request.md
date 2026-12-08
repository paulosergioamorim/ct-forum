# Request: web-forms-rhf

Saved verbatim, 2026-12-08. Context: the user attached `packages/web/src/pages/NewPostPage.tsx`.

> @packages/web/src/pages/NewPostPage.tsx você não está usando `react-hook-form` e está vários useState para páginas de formulário, o que pode gerar lentidão no futuro, além de ser um código muito mais solto e desorganizado, além disso, você criou uma função de validação para validar a criação de post, apesar de eu estar usando o kubb, que constroi schemas de validação em zod automaticamente com a espcecificação openapi do backend. Assim, preciso que você dirija um plano para integrar o react hook form com plugin do zod (zod/mini) no frontend todo, e utilizar já os schemas gerados automaticamente, se preciso, inclua essa convenção no CLAUDE.md do frontend, de sempre usar os schemas que o kubb gerou.

Captures: none.

## Follow-up, 2026-12-08 (after the plan was presented)

> Gostaria de usar o sonner também como "notificador" geral do sistema
