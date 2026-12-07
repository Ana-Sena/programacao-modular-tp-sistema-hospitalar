# MedCare 🏥

Sistema de informação hospitalar desenvolvido como trabalho prático da disciplina de Programação Modular. O MedCare reúne o cadastro de pacientes, profissionais, consultas, internações e quartos em uma interface web conectada a uma API REST.

![Tela de quartos do MedCare, com indicadores de disponibilidade e ocupação](MedCare/docs/medcare-quartos.png)

## Funcionalidades

- Cadastro e consulta de pacientes, com validação de CPF e endereço.
- Cadastro de quartos com tipo e capacidade.
- Consulta de quartos com vagas, quartos lotados e indicadores de ocupação.
- Registro de internações e altas, com controle de capacidade, prevenção de internações simultâneas do mesmo paciente e histórico de entrada, saída e quarto.
- Interface web para operar pacientes, internações, quartos e histórico.
- Respostas de erro padronizadas pela API.

## Tecnologias

- Java 21 e Spring Boot
- Maven
- H2 para persistência de pacientes, quartos e internações
- HTML, CSS e JavaScript para a interface

## Cartão CRC

> Os relatos de etapas abaixo são históricos. A implementação atual usa JDBC,
> agenda compartilhada transacional e API cirúrgica. Consulte as rotas, validações
> e instruções atualizadas no [README do backend](MedCare/src/backend/README.md).

## Sprint 3 — conflitos de agendamento (etapa 1)

Consultas de rotina e especializadas mantêm `data` + `horario` como início e
passam a exigir `dataHoraFim` (`LocalDateTime`) no cadastro e nos construtores.
Exemplo: `data: "2026-12-07"`, `horario: "23:00:00"`,
`dataHoraFim: "2026-12-08T01:00:00"`. O fim também aparece na resposta da API.
São horários locais, sem fuso, seguindo a representação existente. Não há duração
padrão: clientes precisam informar o fim, estritamente posterior ao início.
O intervalo é `[início, fim)`, permitindo consultas consecutivas e a passagem da meia-noite.

`ValidadorAgendamento`, em `dominio.atendimento`, valida intervalos e compara
um par de atendimentos pelos IDs existentes de paciente e profissional, sem
armazenar dados. Alexia pode reutilizar `validarIntervalo` e `validarConflito`.
O chamador deve selecionar registros que ocupam a agenda, excluir o próprio ID
nas alterações e executar validação e gravação sob a mesma proteção de concorrência.
`ConsultaService` faz isso com os métodos sincronizados e o mapa já existente;
valida antes de salvar ou alterar a situação. `CANCELADA` e `NAO_COMPARECEU` não
bloqueiam; todas as outras situações, inclusive `CONCLUIDA`, bloqueiam o intervalo
registrado. O fluxo existente continua proibindo reativar consultas canceladas.
Não existe edição de data, horário, paciente ou profissional nesta API.

`AtendimentoIndisponivelException` estende `IllegalStateException` e aproveita o
tratamento HTTP 409 de `ConsultaErros`, sem criar outro tratamento global.
Emergências permanecem sem agendamento prévio e sem fim obrigatório; não participam
desta validação de agenda, nem recebem novas regras de alocação de recursos.

Pendências com Alexia: `ProcedimentoCirurgico` é separado de `Atendimento` e não
possui armazenamento compartilhado com consultas. Conflitos entre cirurgias e
consultas **ainda não estão resolvidos**. A integração precisará definir o fim
previsto da cirurgia (sem confundi-lo com o fim real), adaptar as associações aos
mesmos IDs, consultar ambos os módulos e garantir atomicidade entre validar e
salvar. O tratamento de exceções da futura API cirúrgica também deverá reconhecer
a exceção. O frontend deverá enviar `dataHoraFim`; não foi alterado nesta etapa.

Testes unitários desta etapa, sem servidor, banco ou contexto Spring:

```sh
cd MedCare/src/backend
mvn -o -Dtest=ConflitosAgendamentoTest,AtendimentoTest,SituacoesAtendimentoTest test
```

## Sprint 3 — filtros e ordenação de emergências (etapa 2)

`GET /consultas` aceita os parâmetros opcionais `pacienteId`,
`medicoResponsavelId` e `situacao`. Os filtros são combinados com `Predicate.and`:
quando mais de um é informado, todos precisam corresponder. Sem parâmetros,
a listagem mantém os registros e a ordem de inserção anteriores.

Exemplos (substitua os IDs pelos valores dos cadastros):

```text
GET /consultas?pacienteId=p1
GET /consultas?medicoResponsavelId=m1
GET /consultas?pacienteId=p1&medicoResponsavelId=m1&situacao=AGENDADA
GET /consultas/emergencias
GET /consultas/emergencias?pacienteId=p1&situacao=AGUARDANDO_AVALIACAO
```

`GET /consultas/emergencias` aceita os mesmos filtros, inclui somente emergências
e ordena explicitamente por CRITICA, ALTA, MODERADA, BAIXA (sem `ordinal()`).
O desempate usa `data` e `horario` de entrada registrados, do mais antigo ao mais
recente, e depois o ID em ordem lexicográfica. Sem filtro de situação, inclui
todas as situações de emergência, inclusive concluídas.

As situações aceitas são os nomes exatos dos enums existentes: AGENDADA,
CONFIRMADA, EM_ATENDIMENTO, CONCLUIDA, CANCELADA, NAO_COMPARECEU e
AGUARDANDO_AVALIACAO. Uma situação conhecida sem registros correspondentes
retorna `[]`, inclusive AGENDADA na rota de emergências. IDs textuais são aceitos;
IDs numéricos devem ser positivos, seguindo a validação já usada no domínio.
Parâmetro informado vazio ou situação desconhecida retorna HTTP 400 pelo
`ConsultaErros` existente. Não se consulta a existência de paciente ou profissional
para buscar: um ID válido sem registros retorna HTTP 200 com `[]`.

Ana e Alexia podem usar `ConsultaColecoes.filtrarEOrdenar(colecao, predicado,
comparador)`, em `util`, com os tipos dos próprios módulos. A operação genérica
não depende de controller, Spring ou armazenamento; produz uma nova lista não
modificável, sem reorganizar ou remover elementos da coleção original. Não faz
cópia profunda dos elementos. No serviço de consultas, os elementos são DTOs de
resposta imutáveis. Um comparador neutro `(a, b) -> 0` preserva a ordem original;
comparadores encadeados com `thenComparing` definem os desempates.

Essas rotas consultam exclusivamente o mapa existente de `ConsultaService`:
rotina, especializada e emergência. Cirurgias não compartilham esse armazenamento
e não estão incluídas; sua integração permanece pendente. As regras de conflitos,
compatibilidade, `dataHoraFim` e transições de situação não foram alteradas.

Verificação desta etapa, incluindo os testes relacionados da etapa anterior:

```sh
cd MedCare/src/backend
mvn -o -Dtest=ConsultaColecoesTest,FiltrosAtendimentoTest,ConsultaApiTest,ConflitosAgendamentoTest,AtendimentoTest,SituacoesAtendimentoTest test
```

Os testes de API usam MockMvc isolado, sem servidor, banco ou contexto Spring completo.

## Sprint 3 — indicadores de atendimentos (etapa 3)

`GET /consultas/indicadores/realizadas?dataInicial=2026-12-01&dataFinal=2026-12-31`
conta somente ROTINA e ESPECIALIZADA em situação CONCLUIDA, incluindo ambas as
datas. As duas datas são obrigatórias, em formato ISO AAAA-MM-DD; datas inexistentes,
ausentes ou período invertido retornam HTTP 400 pelo tratamento existente.
Um período de um único dia é válido. Sem resultados, retorna HTTP 200 com zero:

```json
{"dataInicial":"2026-12-01","dataFinal":"2026-12-31","quantidade":0}
```

Limitação: não existe data efetiva de realização nas consultas. O indicador usa
`data`, a data registrada da consulta, e não a data da mudança para CONCLUIDA nem
`dataHoraFim` (fim do intervalo agendado). Emergências não entram nessa contagem.

`GET /consultas/indicadores/por-modalidade` conta todos os registros do mapa atual,
inclusive cancelados e não comparecimentos. Todas as modalidades aparecem, mesmo
sem registros. Exemplo verificado com MockMvc, com uma rotina concluída e uma
emergência aguardando avaliação:

```json
[
  {"modalidade":"ROTINA","quantidade":1},
  {"modalidade":"ESPECIALIZADA","quantidade":0},
  {"modalidade":"EMERGENCIA","quantidade":1}
]
```

O filtro opcional `?situacao=CONCLUIDA` reutiliza os enums e a validação dos filtros
existentes. No exemplo acima, passa a contar zero emergências. Situação desconhecida
ou vazia retorna HTTP 400. Situação válida sem resultados retorna todas as modalidades
com zero. Não há filtro de período neste segundo indicador.

`ConsultaColecoes.contar` recebe um `Predicate` e `contarPorGrupo` recebe `Predicate`
e `Function`: o primeiro seleciona os registros e a função determina a chave de
agrupamento. O serviço utiliza essas operações de fato; são genéricas, independentes
de Spring e não alteram a coleção original. As contagens usam `long`.

Os indicadores abrangem apenas o armazenamento de `ConsultaService`. Cirurgias
continuam separadas e não são incluídas; não há integração ou persistência nova.
As regras de agendamento, compatibilidade e situações permanecem inalteradas.

Testes relacionados às consultas, sem servidor, banco ou contexto Spring completo:

```sh
cd MedCare/src/backend
mvn -o -Dtest=IndicadoresAtendimentoTest,ConsultaColecoesTest,FiltrosAtendimentoTest,ConsultaApiTest,ConflitosAgendamentoTest,AtendimentoTest,SituacoesAtendimentoTest test
```
