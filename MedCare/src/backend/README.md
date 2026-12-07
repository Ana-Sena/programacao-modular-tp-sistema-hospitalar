# MedCare — Backend

API em Java 21 e Spring Boot para pacientes, quartos, internações, consultas e
profissionais. Os módulos de pacientes, quartos, internações, profissionais, salas cirúrgicas,
consultas, emergências e procedimentos usam H2 com arquivo
local; o banco conserva os registros depois que a aplicação é encerrada.

## Executar e testar

Requisitos: JDK 21+, Maven 3.6.3+; Python 3.9+ para o proxy e Node 20+ para testes
frontend. Consulte o [guia principal](../../../README.md) para comandos completos,
portas alternativas, localização do H2 e validação isolada.

Partindo da raiz do repositório, terminal do backend:

```bash
cd MedCare/src/backend
mvn spring-boot:run
# Outra porta: SERVER_PORT=8081 mvn spring-boot:run
```

Em outro terminal, novamente na raiz:

```bash
python3 MedCare/src/frontend/dev.py
# Backend na 8081 e frontend na 5501:
# MEDCARE_API_URL=http://127.0.0.1:8081 MEDCARE_FRONTEND_PORT=5501 python3 MedCare/src/frontend/dev.py
```

Abra `http://127.0.0.1:5500/assents/templates/index.html#pacientes` (ou a porta
configurada). É necessário o proxy `/api`, não um servidor estático comum.

O H2 normal usa `jdbc:h2:file:./data/medcare;DB_CLOSE_ON_EXIT=FALSE` (sa, sem senha).
`./data` é relativo à pasta de execução: iniciando como acima, o arquivo será
`MedCare/src/backend/data/medcare.mv.db`. `SPRING_DATASOURCE_URL` pode apontar para
um caminho absoluto exclusivo em validações, sem alterar o padrão do projeto.

Testes, a partir da raiz: `mvn -f MedCare/src/backend/pom.xml test`.
Na pasta do backend, basta `mvn test`. Os testes usam H2 em memória, sem acessar
`data/medcare.mv.db`. Exemplos com `-o` abaixo pressupõem dependências já em cache.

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
O reinício completo em H2 temporário em arquivo também foi conferido na etapa 8;
veja o [relatório de validação](../../docs/validacao-sprint3.md).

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
O reinício real com banco temporário em arquivo foi verificado na etapa 8,
com comparação dos registros e conferência das telas.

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

## API cirúrgica e validações (Sprint 3, etapa 5)

| Método | Caminho | Resultado |
| --- | --- | --- |
| POST | `/salas-cirurgicas` | Cadastra sala, 201 |
| GET | `/salas-cirurgicas` | Lista salas na ordem de cadastro, 200 |
| POST | `/procedimentos-cirurgicos` | Agenda procedimento, 201 e Location |
| GET | `/procedimentos-cirurgicos` | Lista procedimentos na ordem de cadastro, 200 |
| GET | `/procedimentos-cirurgicos/{id}` | Busca procedimento, 200 |
| PATCH | `/procedimentos-cirurgicos/{id}/situacao` | Inicia, conclui ou cancela, 200 |
| POST | `/profissionais` | Cadastra profissional, 201 |
| GET | `/profissionais` | Lista profissionais, 200 |

Não há exclusão física nem edição de horário. Salas usam ID textual fornecido pelo
cliente, não vazio; número e andar são obrigatórios (zero e subsolo são permitidos).
Procedimentos preservam o ID inteiro fornecido pelo cliente, agora validado como
positivo, entre 1 e 2147483647. Não há geração automática desses dois IDs.
Paciente e profissional preservam seus IDs textuais gerados no cadastro; nenhum
ID é convertido em outro cadastro. IDs repetidos de sala/procedimento retornam 409.
O POST de sala não fornece Location, pois só há rota de listagem de salas.

Cadastro de sala (`POST /salas-cirurgicas`):

```json
{"id":"sala-1","numero":"101","andar":1}
```

Cadastro de procedimento (`POST /procedimentos-cirurgicos`): substitua os IDs de
paciente e cirurgião abaixo pelos retornados pelos respectivos cadastros reais.
A sala deve ter sido cadastrada antes.

```json
{
  "id":1,
  "pacienteId":"b5b3eb5c-654c-4caf-984d-8afbb8d7f315",
  "cirurgiaoId":"c40d99fa-6efe-4789-9d07-952713dba4fa",
  "salaId":"sala-1",
  "descricao":"Procedimento programado",
  "tipo":"Texto livre do tipo de cirurgia",
  "observacoesPreOperatorias":"Jejum conforme orientação",
  "observacoesPosOperatorias":null,
  "dataHoraPrevista":"2026-12-10T08:00:00",
  "dataHoraFimPrevista":"2026-12-10T10:00:00"
}
```

Descrição, tipo, associações e intervalo previsto são obrigatórios; observações
são opcionais. Datas são locais, sem fuso, com fim estritamente posterior ao início.
O serviço consulta os cadastros reais e verifica a categoria do profissional.
O tipo de cirurgia é texto livre: não há comparação inventada com a especialidade.
Objetos completos, situação e datas efetivas enviados no cadastro são rejeitados
com 400 (também campos desconhecidos). A resposta é um DTO com os mesmos campos,
mais `situacao: "AGENDADO"`, `dataHoraInicio: null` e `dataHoraFim: null`.
O método de serviço que recebe objetos também rejeita estado inicial adulterado.

Transições (`PATCH /procedimentos-cirurgicos/1/situacao`), cada corpo em uma
requisição separada:

```json
{"situacao":"EM_ANDAMENTO"}
```

```json
{"situacao":"CONCLUIDO"}
```

Para cancelar um procedimento agendado ou em andamento:

```json
{"situacao":"CANCELADO"}
```

O início exige AGENDADO; a conclusão exige EM_ANDAMENTO. Não se inicia nem se
cancela um procedimento concluído/cancelado, nem se retorna a AGENDADO.
Repetir uma transição já aplicada retorna 409. Datas efetivas são definidas pelo
domínio. A resposta contém o DTO completo atualizado. Não se aceitam datas ou
outros campos adicionais na transição. O serviço mantém a leitura do estado,
validação e gravação sob `ControleAgenda`, até commit/rollback.

Profissionais exigem `tipo`, `nome` e `registroProfissional` não vazios.
`tipo` mantém as categorias/aliases existentes: `clinicoGeral`, `especialista`,
`cirurgiao` (também grafias com acento e separadores anteriormente aceitas).
Especialistas e cirurgiões exigem especialidade; telefone e e-mail continuam
opcionais. Não foram introduzidas unicidade de registro ou novas máscaras de contato.
A compatibilidade das consultas especializadas foi preservada.

Todos os erros usam `{"mensagem":"..."}`. Os advices têm escopos separados:
`ConsultaErros` atende consultas; `HospitalErros` atende os demais controllers.
Campos inválidos, JSON malformado e `ProfissionalIncompativelException` retornam
400; cadastros referenciados/registro buscado inexistentes retornam 404; conflitos
de agenda, sala, identificador e transições inválidas retornam 409. Uma falha
inesperada de persistência retorna 500 com mensagem genérica, sem SQL ou stack trace.

Verificação sem servidor externo e exclusivamente em H2 em memória:

```sh
mvn -o -Dtest=CirurgiaApiTest,ValidacoesCirurgicasTest,ProfissionalApiTest test
mvn -o test
```

As fixtures antigas passaram a fornecer nome e registro profissional válidos.
O teste de campos opcionais continua verificando especialidade do clínico,
telefone e e-mail nulos; nome e registro agora verificam os valores obrigatórios.
A configuração do banco normal e o schema não foram modificados nesta etapa.

## Filtros e indicadores integrados (Sprint 3, etapa 6)

| Método | Caminho | Parâmetros opcionais |
| --- | --- | --- |
| GET | `/atendimentos` | `pacienteId`, `medicoResponsavelId`, `situacao`, `modalidade` |
| GET | `/atendimentos/indicadores/por-profissional` | Nenhum |
| GET | `/atendimentos/indicadores/por-modalidade` | `situacao` |

Todas as rotas retornam 200. Filtros inválidos retornam 400 no formato
`{"mensagem":"..."}`. Filtros válidos sem resultados retornam `[]` na listagem.
IDs inexistentes são buscas válidas; não exigem um cadastro correspondente para
filtrar. IDs vazios ou numéricos não positivos são inválidos, reutilizando a
validação existente. UUIDs são comparados como texto, nunca convertidos em números.

Exemplos de busca (substitua os IDs pelos cadastros reais):

```text
GET /atendimentos?pacienteId=b5b3eb5c-654c-4caf-984d-8afbb8d7f315
GET /atendimentos?medicoResponsavelId=c40d99fa-6efe-4789-9d07-952713dba4fa&situacao=AGENDADO&modalidade=CIRURGIA
GET /atendimentos?modalidade=EMERGENCIA&situacao=AGUARDANDO_AVALIACAO
```

Resposta de uma cirurgia agendada:

```json
[{
  "id":1,
  "modalidade":"CIRURGIA",
  "pacienteId":"b5b3eb5c-654c-4caf-984d-8afbb8d7f315",
  "medicoResponsavelId":"c40d99fa-6efe-4789-9d07-952713dba4fa",
  "dataHoraInicio":"2026-12-10T08:00:00",
  "dataHoraFim":"2026-12-10T10:00:00",
  "situacao":"AGENDADO"
}]
```

O ID mantém o valor e o tipo do módulo: String nas consultas/emergências e inteiro
nas cirurgias. A chave do registro é **(modalidade, id)**, não somente o ID.
Não se eliminam atendimentos por nome ou por igualdade de IDs entre tabelas.
A listagem traz primeiro consultas/emergências na ordem de cadastro, depois
cirurgias na ordem de cadastro. Não é uma ordenação global por data ou prioridade;
a ordenação clínica existente de `/consultas/emergencias` permanece disponível.

`dataHoraInicio`/`dataHoraFim` representam o intervalo previsto das consultas e
cirurgias, não as datas efetivas cirúrgicas. Na emergência, o início representa
a entrada registrada e o fim é null, sem duração inventada. Os horários são locais,
sem fuso, preservando a precisão armazenada. Paciente e profissional são seus IDs.

Os filtros combinam-se com AND. Modalidades e situações usam os nomes exatos:

| Modalidade | Situações aceitas |
| --- | --- |
| ROTINA / ESPECIALIZADA | AGENDADA, CONFIRMADA, EM_ATENDIMENTO, CONCLUIDA, CANCELADA, NAO_COMPARECEU |
| EMERGENCIA | AGUARDANDO_AVALIACAO, EM_ATENDIMENTO, CONCLUIDA |
| CIRURGIA | AGENDADO, EM_ANDAMENTO, CONCLUIDO, CANCELADO |

Sem modalidade, `situacao` pode ser qualquer nome da tabela e compara-se literalmente.
Por exemplo, CONCLUIDA seleciona consultas/emergências; CONCLUIDO seleciona cirurgias.
Com modalidade, uma situação incompatível retorna 400, mesmo sem registros no banco.

O indicador por profissional conta **todos os registros, de todas as situações**,
inclusive cancelados, não comparecimentos e concluídos. Inclui as quatro modalidades,
uma vez por atendimento, e todos os profissionais cadastrados, com zero quando
necessário. Agrupa por ID, nunca por nome, mantendo a ordem de cadastro profissional:

```json
[
  {"profissionalId":"c40d99fa-6efe-4789-9d07-952713dba4fa","nome":"Helena","quantidade":4},
  {"profissionalId":"d26f907a-8224-4e49-b2c2-6431fb7d8564","nome":"Helena","quantidade":0}
]
```

O indicador integrado por modalidade também conta todas as situações por padrão;
`?situacao=CONCLUIDO`, por exemplo, conta somente cirurgias concluídas e retorna zero
para as outras modalidades. Sempre retorna as quatro modalidades nesta ordem:

```json
[
  {"modalidade":"ROTINA","quantidade":1},
  {"modalidade":"ESPECIALIZADA","quantidade":1},
  {"modalidade":"EMERGENCIA","quantidade":1},
  {"modalidade":"CIRURGIA","quantidade":0}
]
```

Cada relatório usa um único SELECT no H2: UNION ALL para reunir os módulos e,
no relatório profissional, LEFT JOIN com o cadastro na mesma instrução. Assim,
não há leituras separadas de tabelas em instantes diferentes compondo um relatório.
Os DTOs são processados por `ConsultaColecoes`: Predicate combina critérios e
Function agrupa por modalidade ou ID profissional. São resultados locais e
imutáveis, sem cache, mapas de armazenamento ou alteração das coleções originais.
Nenhuma escrita ou bloqueio novo de agenda foi introduzido.

`IndicadorProfissionalService.contarProcedimentosPorProfissional` agora recebe
String, corrigindo a assinatura Long incompatível com os IDs persistidos.
O serviço recebe JdbcTemplate para produzir o novo relatório persistido.
`/consultas`, seus DTOs e seus indicadores permanecem inalterados: por modalidade
continua retornando três modalidades; realizadas por período continua contando
somente ROTINA/ESPECIALIZADA concluídas pela data registrada, com limites inclusivos.
Não inclui emergências ou cirurgias.

Testes novos e suíte completa, sempre com H2 isolado em memória:

```sh
mvn -o -Dtest=AtendimentosIntegradosTest test
mvn -o test
```

## Categoria profissional para as telas (etapa 7)

As respostas existentes de POST/GET `/profissionais` também incluem `tipo`:
`clinicoGeral`, `especialista` ou `cirurgiao`. O valor reflete a subclasse
reconstruída da categoria persistida. Isso permite selecionar cirurgiões habilitados
na tela sem inferir habilitação pelo nome/especialidade. Os campos anteriores,
as regras de cadastro, a persistência e o controle de agenda foram preservados.
