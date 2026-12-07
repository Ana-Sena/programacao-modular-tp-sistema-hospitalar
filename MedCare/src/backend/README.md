# MedCare — Backend

API em Java 21 e Spring Boot para pacientes, quartos, internações, consultas e
profissionais. Os módulos de pacientes, quartos, internações, profissionais e salas cirúrgicas usam H2 com arquivo
local; o banco conserva os registros depois que a aplicação é encerrada.

## Executar

Na pasta `MedCare/src/backend`, com Java 21 e Maven instalados:

```powershell
mvn spring-boot:run
```

A API fica em `http://localhost:8080`. O banco é criado em
`MedCare/src/backend/data/medcare.mv.db` (JDBC URL `jdbc:h2:file:./data/medcare`,
usuário `sa`, sem senha).

Para abrir a interface, em outro terminal entre em
`MedCare/src/frontend/assents` e execute:

```powershell
python -m http.server 5500
```

Abra `http://localhost:5500/templates/`. A interface usa a API local e mostra as mensagens
de validação retornadas pelo backend.

## Testes

Na pasta do backend, execute:

```powershell
mvn test
```

Os testes usam um banco H2 em memória, separado do arquivo de desenvolvimento.

## Endpoints

| Método | Caminho | Operação |
| --- | --- | --- |
| POST | `/pacientes` | Cadastrar paciente |
| GET | `/pacientes` | Listar pacientes |
| GET | `/pacientes/{id}` | Consultar paciente |
| PUT | `/pacientes/{id}` | Atualizar nome, contato e endereço |
| POST | `/quartos` | Cadastrar quarto |
| GET | `/quartos` | Listar quartos com ocupação e vagas |
| GET | `/quartos/{id}` | Consultar quarto |
| GET | `/quartos/disponiveis` | Listar quartos que ainda têm vagas |
| GET | `/quartos/ocupados` | Listar quartos sem vagas |
| GET | `/quartos/indicadores` | Total de quartos e vagas disponíveis/ocupadas |
| POST | `/internacoes` | Registrar entrada |
| GET | `/internacoes` | Consultar histórico de internações |
| GET | `/internacoes/{id}` | Consultar uma internação |
| PATCH | `/internacoes/{id}/situacao` | Registrar alta |

Datas usam `AAAA-MM-DD`. Cadastros retornam `201 Created` e o cabeçalho `Location`.
Erros da API usam o formato `{"mensagem":"..."}`.

## Regras de pacientes, quartos e internações

- O CPF é validado e único; o cadastro e o endereço são gravados no banco.
- Enfermarias aceitam capacidade configurável. Apartamentos e UTIs têm uma vaga.
- A ocupação é calculada pelas internações ativas, sem estado duplicado no quarto.
- Uma entrada exige paciente, quarto e profissional existentes. O paciente não pode
  ter outra internação ativa e o quarto precisa ter vaga.
- Entrada e alta são transacionais e serializadas no banco para proteger a última
  vaga de operações concorrentes.
- A alta libera a vaga sem apagar o registro histórico. Repetir a mesma alta é
  idempotente; não é possível reabrir a internação nem trocar a data de alta.
- `QuartoSemVagasException` representa a tentativa de ocupar um quarto lotado e
  retorna `409 Conflict`.
- A tela de quartos consome filtros funcionais para quartos com vagas e lotados, e
  apresenta indicadores de ocupação calculados pelo backend.

Consultas, emergências e procedimentos cirúrgicos ainda mantêm seus registros em memória nesta etapa. O
histórico da tela mostra as consultas disponíveis na sessão atual e o histórico
persistente de internações.

## Persistência de profissionais e salas (Sprint 3, etapa 2)

`profissionais` armazena ID, categoria, nome, registro profissional, especialidade,
telefone e e-mail. A categoria (`CLINICO_GERAL`, `ESPECIALISTA`, `CIRURGIAO`)
reconstrói a subclasse correta, inclusive a habilitação usada pelas cirurgias.
Os atributos opcionais continuam aceitando os valores admitidos pelo serviço.
`salas_cirurgicas` armazena ID, número e andar. Ambas as tabelas têm uma sequência
interna de cadastro para preservar a ordem das listagens; ela não substitui os IDs.

Profissionais continuam usando UUID em `String`; salas preservam o ID textual
fornecido. Consultas e internações usam esse mesmo ID profissional; procedimentos
associam o objeto recuperado, sem conversão numérica ou criação de outro cadastro.
A reconstrução mantém o ID original. Alterar um objeto retornado não grava no banco;
não foi acrescentada uma operação de atualização nesta etapa.

O schema usa `CREATE TABLE IF NOT EXISTS`, sem apagar ou substituir cadastros.
Não há exclusão em cascata nem migração dos antigos mapas. Internações antigas que
referenciem profissionais perdidos antes desta implementação não são reparadas
automaticamente; não se criam profissionais fictícios para satisfazer associações.

Os testes usam H2 em memória exclusivo e o mesmo `schema.sql`, verificando leitura
por novas instâncias, categorias, campos, associações e reaplicação do schema.
Isso não substitui uma verificação de reinício completo da aplicação, ainda pendente.

Próxima etapa: persistir consultas, emergências e procedimentos, seus estados e
intervalos e suas associações aos IDs existentes. Reservas cirúrgicas ainda dependem
dos procedimentos em memória e são perdidas com eles; persistir a sala não persiste
sua agenda. Conflitos cruzados e atomicidade da agenda permanecem fora desta etapa.
