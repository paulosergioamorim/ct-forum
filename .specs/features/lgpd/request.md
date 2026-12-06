# Request: lgpd

User messages, verbatim, in order.

1. "o que precisa para desenvolver a feat da lgpd"
2. "de onde você está tirando as info sobre a LGPD"
3. "sim, faça a pesquisa nas fontes oficiais"
4. "O projeto ainda não é atrelado à universidade, por enquanto é apenas pessoal."
5. "salve a consulta da lei no ai-memory"
6. Answers to the table below:

   "1 - ok
   2 - ok
   3 - ok
   4 - remover imediatamente
   5 - ok
   6 - ok
   7 - ok
   8 - ok
   9 - explique melhor: usuário foi banido, apagou conta, e tentou se cadastrar de novo com mesmo email?
   10 - ok
   11 - ok
   12 - não pode"

7. "4 - reverta a decisão, deixe 90 dias e documente a decisão" (AD-053; replaces the "4 - remover imediatamente" of message 6)

## Table the answers refer to

| # | Tema | Proposta |
| --- | --- | --- |
| 1 | Posts e comentários | manter o texto, com autor "usuário removido" |
| 2 | Apagar também o texto | opção na hora de excluir |
| 3 | Anexos | apagar todos |
| 4 | Evidências de moderação | manter até o fim dos 90 dias e documentar; rever se o projeto for aberto a outras pessoas |
| 5 | Votos | apagar os registros e manter o `score` |
| 6 | Denúncias e ações de moderação | trocar o `sub` por um identificador sem vínculo e limpar o texto livre |
| 7 | Prazo de arrependimento | 7 dias, com cancelamento |
| 8 | Usuário banido | pode exportar e excluir |
| 9 | Banido que se recadastra | não guardar hash do e-mail |
| 10 | Exportação | JSON imediato, com origem e finalidade dos dados e links temporários dos arquivos |
| 11 | Menções `@apelido` em texto alheio | deixar como estão e não liberar o apelido |
| 12 | Admin excluir conta de terceiro | fora da primeira versão |

Slices proposed: S1 export, S2 deletion request and cancel, S3 effective deletion in the API, S4 deletion in Keycloak.

Roadmap item (ROADMAP.md, Fase 3): "LGPD: exportação e exclusão de conta e dados." Done when: "LGPD preserva a árvore de comentários (anonimização) e remove dados pessoais do Keycloak e da API."
8. "A, i" - answers to: "9. Banido que se recadastra. Opções: A, não guardar nada, e ele volta sem banimento; B, guardar um hash do e-mail dele; C, só desativar a conta no Keycloak." and "Texto removido pela moderação [...] Se o autor excluir a conta: (i) Mesma regra dos arquivos: o texto fica até 90 dias depois da remoção e então é apagado; (ii) Manter sem prazo, com autor 'usuário removido'."
9. Answers to the table below (14 still open):

   "13 - ok
   14 - explique \"id novo\"
   15 - ok
   16 - ok
   17 - ok
   18 - ok
   19 - ok
   20 - ok
   21 - ok
   22 - ok"

## Second table the answers refer to

| # | Pergunta | Recomendação |
| --- | --- | --- |
| 13 | Durante os 7 dias, a conta funciona como? | normalmente, com o conteúdo visível; só um pedido explícito cancela a exclusão (entrar de novo não cancela) |
| 14 | Como aparece o autor do conteúdo mantido? | `author` no formato de hoje, com apelido "usuário removido" e um id novo, sem vínculo com a conta |
| 15 | Se o usuário optar por apagar os textos, como fica o post ou comentário? | como apagado pelo autor: somem título, texto e autor; as respostas de outras pessoas ficam |
| 16 | Conteúdo que ele já tinha apagado antes (o texto ainda está no banco) | apagar o texto sempre na exclusão da conta |
| 17 | Notificações | apagar as que recebeu e as que ele provocou nos outros |
| 18 | O que entra na exportação? | perfil; nome, e-mail e usuário que vierem no token; posts e comentários, inclusive apagados e removidos; votos; anexos; denúncias que fez; notificações recebidas; punições sofridas, com data e motivo. Nunca quem moderou ou quem o denunciou |
| 19 | Limite de exportações | 3 seguidas, depois 1 a cada 20 minutos; moderador e admin sem limite |
| 20 | Como confirmar o pedido de exclusão? | enviar o próprio apelido no pedido |
| 21 | Moderador ou admin pode excluir a própria conta? | sim, com as mesmas regras |
| 22 | Avisar por e-mail do pedido e da exclusão? | não na primeira versão |

10. "14 - A, pode escrever o plano"

11. "o plano deve usar um client especifico forum-account"

12. "explique melhor 1, 3, 6. O resto ok" - about the seven assumptions presented as: 1 moderator's removal reason kept; 2 reports by others kept; 3 open reports stay in the queue; 4 export omits who caused a notification; 5 retained file names kept until the file goes; 6 Keycloak's own account deletion disabled; 7 export in one response.

13. "1 b, 3 a, 6 ok" - answers to: 1 removal reason: a) keep forever, b) erase with the removed text 90 days after the removal, c) erase at account deletion; 3 open reports about erased content: a) stay in the queue, b) close automatically; 6 Keycloak's own account deletion stays disabled.

14. "parece-me que é possível paralelizar a feat com worktree e subagents, visto que atinge vários módulos"
15. "muitos agentes não, no máximo 2 ou 3"
16. "salve isso no plan" - about the arrangement with 3 agents proposed after message 15.
17. "@.specs/features/lgpd/ implemente"
18. "Sobre o forum-account, acho que seria melhor a exclusão manual a partir do painel do kc, quando requisitado, por agora, ao invés de ter uma possibilidade de vazamento de uma chave tão sensível" - answered with the flow and four items: 1 two ADMIN routes, list and confirm; 2 an hourly log warning; 3 a confirmation is not undone and only an erased account takes one; 4 now, on `feat/lgpd`, before the PR.
19. "3 - estabelecemos período de cancelamento de 7 dias. o admin pode apagar o usuário no kc antes?"
20. "como é esse aviso de log"
21. "como o kc sabe quais são as contas que pediram deleção?"
22. "pode atualizar o plano e implementar em um subagente, mas já penso no futuro em implementar um sistema de emails. salve isso no ai-memory"
