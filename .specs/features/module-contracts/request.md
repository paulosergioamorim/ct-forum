# Request: module-contracts

## User message (2026-12-05), verbatim

> Atualmente, a dependência entre módulos é feita por meio de implementações concretas. Seria interessante deixar na raiz de cada módulo apenas interfaces e tipos de dados compartilhados e jogar todas as implementações concretas para `internal`, como o projeto ainda está no começo, não vejo problema, e colocar testes de arquitetura para garantir as invariantes. as vantagens que vejo no desenvolvimento agêntico é o agente ler apenas a interface quando precisar utilizar um módulo, e não toda a implementação

## Previous message of the same conversation, for context

> os controllers poderiam ficar dentro do diretório `internal`?
