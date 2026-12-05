# LGPD: o que as fontes oficiais dizem

Pesquisa de 2026-12-05. Não é parecer jurídico: a validação é do encarregado de dados ou do jurídico da universidade.

**Como ler.** Texto entre aspas é citação exata (a ferramenta de leitura limita cada trecho a 125 caracteres, exceto onde veio inteiro). O resto é paráfrase de uma leitura automatizada: confira no link antes de depender de uma palavra. "Por busca" quer dizer que só vi o resumo do buscador, não a página.

## Lei 13.709/2018 (LGPD)

Fonte: <https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709.htm> (página original com notas de alteração, não a compilada; a emenda mais recente vista é a Lei 15.352/2026).

| Artigo | Conteúdo (paráfrase) | Efeito no plano |
| --- | --- | --- |
| 5, I, III, XI, XIV | dado pessoal é de pessoa identificada ou identificável; anonimização tira a possibilidade de associação; eliminação é apagar do banco | define o que exportar e o que conta como apagado |
| 6, III | necessidade: o mínimo para a finalidade | não guardar o que a exclusão não precisa guardar (ex.: hash de e-mail de banido) |
| 12 | dado anonimizado não é dado pessoal, salvo se a anonimização puder ser revertida com meios próprios ou esforço razoável | trocar o autor não basta se o `sub`, uma menção `@apelido` ou o texto ainda identificam |
| 14 | tratamento de dados de crianças e adolescentes no melhor interesse; dados de criança pedem consentimento de um responsável | confirmar se há menores entre os usuários |
| 15 e 16 | terminado o tratamento, os dados são eliminados; podem ser conservados para: obrigação legal ou regulatória; estudo por órgão de pesquisa; transferência a terceiro nos termos da lei; uso exclusivo do controlador, anonimizados | a retenção de 90 dias de evidências, identificadas, não se encaixa claramente em nenhum item: perguntar ao encarregado |
| 18 | direitos: confirmação, acesso, correção, anonimização/bloqueio/eliminação do excessivo ou ilícito, portabilidade (conforme regulamento), eliminação do tratado com consentimento (salvo art. 16), informação sobre compartilhamento | exportação e exclusão; o alcance da eliminação depende da base legal |
| 18, §§3-6 | pedido expresso do titular, sem custo; se não der para atender de imediato, responder com as razões; informar quem recebeu os dados sobre correção ou eliminação | a exclusão precisa de um pedido registrado e de resposta |
| 19 | confirmação ou acesso: de imediato em formato simplificado, ou declaração completa em até 15 dias, com origem dos dados, inexistência de registro, critérios e finalidade; §3: cópia eletrônica integral quando a base é consentimento ou contrato | exportação síncrona atende; incluir origem, critérios e finalidade |
| 23 | regras próprias para o poder público (finalidade pública, interesse público) | depende de a universidade ser pública ou privada |
| 37, 41 | registro das operações de tratamento; indicar encarregado com contato público | obrigações da instituição, fora do código da API |
| 46, 49 | medidas de segurança desde a concepção; sistemas estruturados para atendê-las | vale para a exportação (autenticação, links temporários) |

## Lei 12.965/2014 (Marco Civil)

Fonte: <https://www.planalto.gov.br/ccivil_03/_ato2011-2014/2014/lei/l12965.htm>

- Art. 15, caput (inteiro): "O provedor de aplicações de internet constituído na forma de pessoa jurídica e que exerça essa atividade de forma organizada, profissionalmente e com fins econômicos deverá manter os respectivos registros de acesso a aplicações de internet, sob sigilo, em ambiente controlado e de segurança, pelo prazo de 6 (seis) meses, nos termos do regulamento."
  - **Correção do que foi dito antes na conversa:** a guarda obrigatória não vale para qualquer provedor, só para quem preenche essas condições. Uma ordem judicial pode exigir guarda de outros (§1).
- Art. 7, X: "exclusão definitiva dos dados pessoais que tiver fornecido a determinada aplicação de internet, a seu requerimento," (o trecho continua; a lei prevê ressalvas de guarda obrigatória, não lidas por inteiro).
- Art. 16, caput: "Na provisão de aplicações de internet, onerosa ou gratuita, é vedada a guarda:"; item II trata de dados excessivos para a finalidade consentida, salvo as hipóteses da LGPD.
- Decreto 8.771/2016, art. 13, §2: orienta reter a menor quantidade possível de dados (<https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2016/decreto/d8771.htm>; a página mostra alterações do Decreto 12.975/2026, não analisadas).

## ANPD (por busca)

- Não apareceu resolução que regulamente os direitos do titular e seus prazos; o tema consta em andamento na agenda regulatória ([balanço 1º semestre de 2026](https://www.gov.br/anpd/pt-br/assuntos/regulacao/agenda-regulatoria-1/agenda-regulatoria-2025-2026/balanco-agenda-regulatoria-2025-2026-01-2026.pdf/@@display-file/file)). Conferir em [regulamentações da ANPD](https://www.gov.br/anpd/pt-br/acesso-a-informacao/institucional/atos-normativos/regulamentacoes_anpd).
- Guia do Poder Público: ao fim do tratamento os dados são, em regra, eliminados, observadas as normas de gestão de documentos e arquivos ([guia](https://www.gov.br/anpd/pt-br/centrais-de-conteudo/materiais-educativos-e-publicacoes/guia-poder-publico-anpd-versao-final.pdf/@@display-file/file)). Se a universidade for pública, a tabela de temporalidade dela pode mandar guardar parte dos dados.

## Situação do projeto

Informado em 2026-12-05: "O projeto ainda não é atrelado à universidade, por enquanto é apenas pessoal."

- LGPD, art. 3: aplica-se a tratamento feito por pessoa natural ou jurídica, no território nacional (paráfrase).
- LGPD, art. 4, I (citação): "I - realizado por pessoa natural para fins exclusivamente particulares e não econômicos;" são casos a que a lei **não** se aplica.
- Leitura de engenharia, não jurídica: só com dados de desenvolvimento não há titular real. Se o fórum for aberto a outras pessoas, é improvável que o tratamento seja "exclusivamente particular", e quem opera passa a ser o controlador.
- Marco Civil, art. 15: a guarda obrigatória não alcança pessoa natural sem fins econômicos.

## Decisão sobre as evidências (AD-053)

Em 2026-12-05 o usuário decidiu manter as evidências de moderação pelos 90 dias mesmo quando a conta é excluída. Risco aceito: o art. 16 não prevê claramente essa conservação com dados identificados. Rever antes de abrir o fórum a outras pessoas.

## Perguntas para a universidade (só se o projeto vier a ser dela)

1. É pública ou privada? Muda a base legal (arts. 7 e 23), o peso da gestão documental e a leitura do art. 15 do Marco Civil.
2. Qual a base legal do tratamento no fórum?
3. Pode reter por 90 dias, identificadas, as evidências de conteúdo removido, depois de um pedido de exclusão?
4. Há norma interna ou tabela de temporalidade que obrigue a guardar posts, denúncias ou registros de moderação?
5. Há usuários menores de 18 anos?
6. Quem é o encarregado e por onde chegam os pedidos?

## Não verificado

Texto compilado da LGPD; arts. 7 e 11 por inteiro com seus parágrafos; resoluções da ANPD lidas na íntegra; ECA e legislação sobre crianças e adolescentes no ambiente digital; normas da própria universidade.
