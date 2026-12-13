# web-lgpd: pedido

Mensagens do usuário, verbatim, 2026-12-13.

1. "Qual o próximo passo do roadmap"
2. "/mattpocock-skills:grilling comece a planejar o plano das telas de lgpd"
3. "Sim para todas" (resposta à rodada 1, abaixo)

## Rodada 1 (todas aceitas como recomendado)

- Q1: os cartões "Seus dados" e "Excluir conta" entram em `/profile` como no protótipo, na ordem "Seu perfil", "Atalhos", "Seus dados", "Excluir conta", "Sair"; coluna única também no desktop.
- Q2: "Baixar meus dados" baixa na hora `forum-meus-dados-<data do dia>.json` e mostra o resumo "Exportação pronta" com as contagens; não há segundo botão.
- Q3: o resumo ganha a linha "Ações de moderação", mostrada mesmo com 0; origem e finalidade das seções ficam só no arquivo.
- Q4: o limite de exportações é um toast; "O apelido não confere." fica sob o campo; nenhum mostra o código do erro.
- Q5: pedir exige só o apelido; "Cancelar exclusão" age direto; um toast ao concluir cada um.
- Q6: com 401 `account_deleted`, uma tela cheia "Conta excluída" com uma frase curta e o botão "Sair", sem tentar o login de novo.
- Q7: o aviso de exclusão agendada aparece só em `/profile`.
- Q8: o plano cobre só as telas; a "LGPD no deploy" fica para o plano de deploy.
4. "Sim" (resposta à rodada 2: Q9 e o resumo do entendimento)

## Rodada 2 (aceita como recomendado)

- Q9: a tela "Conta excluída" diz "Os dados desta conta foram apagados do fórum e ela não pode mais ser usada." e tem o botão "Sair", que encerra a sessão no Keycloak e leva à tela de login.
- Entendimento confirmado: cartões como no protótipo, para todo usuário logado (banido, moderador e admin também); fora do plano: mudanças na API, retenção de logs e backups e alerta de exclusões pendentes.
