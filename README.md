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

## Pré-requisitos

- JDK 21
- Maven
- Node.js e npm, para servir a interface localmente

## Como executar

A aplicação usa dois terminais: um para a API e outro para a interface.

### 1. Iniciar a API

Na raiz do repositório, execute:

```powershell
cd MedCare/src/backend
mvn spring-boot:run
```

A API estará disponível em `http://localhost:8080`. O banco H2 é criado em `MedCare/src/backend/data/medcare.mv.db` e mantém pacientes, quartos e internações entre execuções.

### 2. Iniciar a interface

Em outro terminal, execute:

```powershell
cd MedCare/src/frontend/assents
npx --yes http-server -p 5500
```

Acesse `http://localhost:5500/templates/` no navegador. Na primeira execução, o `npx` pode baixar o pacote `http-server`.

### 3. Cadastrar um profissional para internações

O cadastro de internação exige um profissional existente. Como o módulo de profissionais ainda mantém os registros em memória, cadastre um profissional pela API após iniciar o backend caso a lista de profissionais esteja vazia:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/profissionais `
  -ContentType "application/json" `
  -Body '{"tipo":"especialista","nome":"Maria","registroProfissional":"CRM-MG 456","especialidade":"Ortopedia","telefone":"31999999999","email":"maria@exemplo.com"}'
```

Depois, recarregue a interface para atualizar a lista de profissionais.

## Testes

Na pasta `MedCare/src/backend`, execute:

```powershell
mvn test
```

A suíte usa H2 em memória para não alterar o banco de desenvolvimento.

## API

A API base é `http://localhost:8080`. Os principais recursos são:

| Método | Caminho | Descrição |
| --- | --- | --- |
| `GET`, `POST` | `/pacientes` | Listar e cadastrar pacientes |
| `GET`, `PUT` | `/pacientes/{id}` | Consultar e atualizar paciente |
| `GET`, `POST` | `/quartos` | Listar e cadastrar quartos |
| `GET` | `/quartos/disponiveis` | Listar quartos que ainda têm vagas |
| `GET` | `/quartos/ocupados` | Listar quartos lotados |
| `GET` | `/quartos/indicadores` | Consultar indicadores de quartos e vagas |
| `GET`, `POST` | `/internacoes` | Consultar histórico e registrar internação |
| `GET` | `/internacoes/{id}` | Consultar uma internação |
| `PATCH` | `/internacoes/{id}/situacao` | Registrar alta |
| `GET`, `POST` | `/profissionais` | Listar e cadastrar profissionais |
| `GET`, `POST` | `/consultas` | Listar e cadastrar consultas |

As datas da API usam o formato `AAAA-MM-DD`. Os erros retornam JSON no formato `{"mensagem":"Descrição do erro."}`. Detalhes dos contratos de pacientes, quartos e internações estão no [README do backend](MedCare/src/backend/README.md).

## Estrutura do projeto

```text
MedCare/
├── docs/                 Diagramas e documentação
└── src/
    ├── backend/          API Spring Boot e testes JUnit
    └── frontend/         Interface HTML, CSS e JavaScript
```

## Equipe

- [Alexia Andrade](https://github.com/aalexiaandrade)
- [Ana Júlia Sena](https://github.com/Ana-Sena)
- [Evelyn Costa](https://github.com/Evycostzocn)

## Diagrama UML

[Diagrama UML do MedCare](MedCare/docs/Diagrama%20UML%20-%20MedCare.pdf)
