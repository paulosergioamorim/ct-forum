# Captures

Binding source: design prototype "Fórum universitário — protótipo de design"
(https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, version `1796559159-adc6`, read 2026-12-07).

Structural captures are the artboard sources, copied as read: `main.dc.html` (Feed, whose header and navigation are the
shell), `login.dc.html` (Login (Keycloak)) and `nao-encontrado.dc.html` (Não encontrado e sem permissão). Their inline
styles hold every colour, size and label. The other seven artboards (`Post`, `Novo`, `Notificacoes`, `Busca`, `Perfil`,
`Moderacao`, `Admin`) bind the plans that build those screens and are not copied here.

PNG renders (390x844, scale 2) made 2026-12-07 by `render.mjs` (needs `playwright-core` and the Playwright Chromium
headless shell; it runs each artboard's `renderVals()` and expands `{{ }}`, `sc-if` and `sc-for`): `main-light|dark`,
`login-light|dark`, `login-erro-credenciais`, `login-erro-campos-vazios`, `nao-encontrado-404-light|dark` and
`nao-encontrado-403-light|dark`. They may differ from claude.ai in small ways.

Known defect of the source, not to be copied: in `main-*` the category chips row is squeezed vertically because the
scrolling column shrinks its flex children when the content overflows. The chips are 44 px tall in the code.
