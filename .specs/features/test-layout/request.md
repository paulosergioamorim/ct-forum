# Request

o jeito que você separou os arquivos de testes não ficou bom: cada arquivo testa verticalmente um módulo por completo (controller, lógica de negócio, integração). Isso não ficou bom. Minha sugestão: divisão macro (unit tests e integration tests). você pode ter uma pasta `integration` para a subdivisão de testes de integração, e a subdivisão de unit tests ficará plana mesmo. Depois, a divisão vai por módulo. Dentro de cada módulo, um arquivo testa Controller (PostController), outro testa as lógicas de negócio (PostService ou Policy).
