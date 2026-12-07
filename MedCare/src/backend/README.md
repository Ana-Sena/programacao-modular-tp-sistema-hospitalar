# MedCare — Backend

API em Java 21 e Spring Boot para pacientes, quartos, internações, consultas e
profissionais. Os módulos de pacientes, quartos, internações, profissionais, salas cirúrgicas,
consultas, emergências e procedimentos usam H2 com arquivo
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

Consultas, emergências e procedimentos cirúrgicos também são persistidos. O histórico
consulta os registros gravados, sem depender da sessão anterior do serviço.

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

A persistência de consultas, emergências e procedimentos foi acrescentada na etapa 3.
O controle compartilhado de conflitos foi integrado na etapa 4, descrita abaixo.


## Persistência de atendimentos e procedimentos (Sprint 3, etapa 3)

`atendimentos` reúne ROTINA, ESPECIALIZADA e EMERGENCIA: ID UUID textual,
paciente, profissional, data, horário, término aplicável, situação e campos próprios
(motivo, observações, especialidade ou prioridade). Emergências continuam sem término
previsto e sem confirmação de agendamento. `procedimentos_cirurgicos` mantém o ID
inteiro existente e grava paciente, cirurgião, sala, descrição, tipo, observações
pré/pós-operatórias, intervalo previsto, datas efetivas e situação.

As novas tabelas têm chaves estrangeiras para os cadastros existentes, restrições de
modalidade/situação/intervalo e sequência interna para preservar a ordem de inserção.
Horários e timestamps usam precisão de nanossegundos, sem conversão de fuso.
O schema apenas acrescenta tabelas com `IF NOT EXISTS`: não recria dados existentes,
não adiciona cascatas nem migra os registros que antes existiam apenas em mapas.

A leitura usa fábricas de reconstrução que restauram a situação salva, sem executar
transições artificiais nem recalcular datas efetivas. Objetos recuperados não são uma
segunda fonte de armazenamento. Alterar seus setters não grava no banco.
Consultas continuam usando `alterarSituacao`; cirurgias usam os métodos de serviço
`iniciarProcedimento(id)`, `concluirProcedimento(id)` e `cancelarProcedimento(id)`.
Esses métodos carregam o registro, aplicam a regra de domínio e gravam situação e
datas em transação. Não foram criados endpoints cirúrgicos nesta etapa.

Filtros, ordenação por prioridade, indicadores e verificações atuais de conflitos e
reservas leem os dados persistidos. Falhas não fazem fallback para memória. Testes
usam somente H2 em memória: novas instâncias, preservação dos estados e associações,
rejeições sem alteração parcial, rollback, reaplicação do schema e ampliação de uma
base da etapa 2 preenchida (fixture `src/test/resources/schema-etapa2.sql`).
Reinício completo da aplicação com banco em arquivo não foi executado.

As limitações de conflitos cruzados e atomicidade desta etapa foram tratadas na
etapa 4. Emergências continuam sem intervalo de ocupação definido.


## Agenda compartilhada e operações atômicas (Sprint 3, etapa 4)

`ControleAgenda` consulta as duas tabelas diretamente, sem dependência entre os
serviços de consultas e cirurgias. Reutiliza `ValidadorAgendamento` para conflitos
de paciente/profissional entre consultas, entre consulta e cirurgia em qualquer
ordem, e entre cirurgias, inclusive em salas diferentes. A sala também é verificada.
Os intervalos são `[início, fim)`, permitindo horários consecutivos.

Consultas CANCELADA/NAO_COMPARECEU e cirurgias CANCELADO liberam o intervalo.
Todas as outras situações, inclusive concluídas, continuam ocupando seu intervalo
registrado. Ao revalidar um registro, somente a combinação de módulo e ID é ignorada;
o ID textual de consulta `1` não é o mesmo registro que a cirurgia de ID inteiro `1`.

O padrão de bloqueio das internações foi reaproveitado em uma linha separada de
`hospital_lock`: ID 1 permanece para internações; ID 2 é exclusivo da agenda.
A inicialização insere a linha 2 somente se estiver ausente, sem apagar dados.
Cada cadastro e alteração de situação entra em `TransactionTemplate` e adquire
`SELECT ... FOR UPDATE` antes de carregar o estado ou consultar disponibilidade.
A gravação usa a mesma conexão transacional. A linha permanece bloqueada até o
commit/rollback, inclusive quando o método participa de uma transação externa.
Isso também protege instâncias dos serviços construídas diretamente, sem proxy.

O isolamento efetivo deve ser READ_COMMITTED (padrão do H2 utilizado): outro nível
é recusado para evitar leituras de uma fotografia anterior à aquisição do bloqueio.
Falhas não fazem retry automático nem permitem continuar gravando. Conflitos de
paciente/profissional usam `AtendimentoIndisponivelException`; sala ocupada mantém
seu erro 409. Timeout/conflito de bloqueio recebe mensagem genérica 409, sem SQL.
Não há bloqueio estático nem dependência de `synchronized` para garantir a agenda.

Limites: uma única linha serializa todas as gravações da agenda, mesmo de recursos
distintos, favorecendo simplicidade em vez de maior paralelismo. Emergências entram
na proteção transacional para evitar sobrescrita de situação, mas não são comparadas
como ocupações: não há duração, agendamento ou término obrigatório. Portanto, sua
ocupação real de pacientes/profissionais não é modelada por este controle.
Gravações diretas por SQL que contornem os serviços não participam deste protocolo.

Os testes em H2 isolado usam instâncias diferentes, conexões independentes,
`CountDownLatch` e esperas limitadas, sem sleep. Verificam disputas de recursos,
transições incompatíveis, estados após commit/rollback, retenção do bloqueio de uma
transação externa e mensagem de timeout. Nenhum servidor externo ou banco de
desenvolvimento é necessário.
