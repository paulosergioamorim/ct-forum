# Request (verbatim)

vamos começar a desenvolver a feature de notificações no web

(Started with `/mattpocock-skills:grilling`. Claude read the repo and the prototype artboard `Notificacoes` and asked Q1 to Q7; the user answered:)

Ok, para todas, exceto sobre paginação, que acho que teve uma confusão, feed usa de fato infiniteQuery

(Claude corrected Q3 to infinite scroll with `useNearEnd`, then asked Q8 to Q12 about the prototype's differences; the user asked for the pros and cons of `useInfiniteQuery`, then "anote isso", "anote no ai-mem". Then:)

Tudo ok

Q9 - Seguir seu Q6
Q8 - Alterar API para incluir parâmetro de filtrar apenas não lidas, e aproveitar e investigar se não seria mais adequado usar PUT no <notification>/read ao inves POST (questão de indepotência), em alto nível tendo a concordar mais com um PUT, mas olhando o código final no repository, a decisão de POST parece adequada
Q10 - Ok
Q11 - Ok, no protótipo, não tem a navigation bar, mas deve ter
Q12 - Ok

Ok, concordo com suas sugestões. Apenas uma sugestão paralela que queria que você fizesse. Nas migrações, você está criando as restrições de integridade como CHECKS de enums inline na definição de tabela. Fica mais limpo, e por de baixo dos panos o postgres vai dar um nome a esse constraint de qualquer jeito, mas caso eu queria, por exemplo, alterar a restrição de integridade e colocar mais valores primeiro eu vou ter que buscar qual nome o sgbd atribuiu ao constraint, enquanto poderia estar explícito na migração. Acredito que isso pode virar uma convenção na hora de escrever migrações

Sim

(The last "Sim" confirmed Claude's final summary of the shared understanding. The convention on named `CHECK` constraints became AD-085 and was written before the plan.)

Captures: the artboard `Notificacoes` of the design prototype, copied to `captures/notificacoes.dc.html` and rendered in `captures/` (see the plan's Sources).

The decisions of Q1 to Q7 and Q13 to Q16, as Claude asked them and the user accepted them, are in `notes.md` and in the plan.
