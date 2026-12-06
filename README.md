# MedCare 🏥
> Trabalho prático sistema hospitalar

O **Sistema de Informação Hospitalar** visa substituir registros manuais por uma plataforma centralizada e confiável para a gestão de rotinas médicas e administrativas[cite: 1]. A solução aplica conceitos avançados de Programação Orientada a Objetos (POO), arquitetura em camadas, persistência de dados e regras de negócio complexas para garantir a integridade das informações.

## 👥 Integrantes

* [Alexia Andrade](https://github.com/aalexiaandrade)
* [Ana Júlia Sena](https://github.com/Ana-Sena)
* [Evelyn Costa](https://github.com/Evycostzocn)


## 📊 Diagrama UML


## Cartão CRC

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
