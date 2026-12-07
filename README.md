# MedCare 🏥

Sistema hospitalar acadêmico da disciplina de Programação Modular. A Sprint 3 reúne
pacientes, profissionais, consultas, emergências, internações, quartos, salas e
procedimentos cirúrgicos, com frontend HTML/CSS/JavaScript e API Spring Boot/JDBC/H2.

## Requisitos

- JDK **21 ou superior** (o projeto compila para Java 21) e Maven **3.6.3 ou superior**.
- Python **3.9 ou superior** para o proxy local e seus testes.
- Node.js **20 ou superior**, somente para os testes e verificações JavaScript.
- Navegador moderno. Não há instalação de pacotes npm nem build de frontend.
- Maven precisa das dependências: na primeira execução, permita o download normal.
  `-o` só funciona quando as dependências já estão no cache local.

## Executar localmente

Comandos abaixo em shell Bash, partindo da **raiz deste repositório**.

**Terminal 1 — backend:**

```bash
cd MedCare/src/backend
mvn spring-boot:run
```

**Terminal 2 — frontend/proxy, novamente a partir da raiz:**

```bash
python3 MedCare/src/frontend/dev.py
```

Abra **http://127.0.0.1:5500/assents/templates/index.html#pacientes**.
O proxy encaminha `/api` para `http://127.0.0.1:8080`. Não abra por `file://` nem
use `python -m http.server`: essas opções não oferecem o proxy exigido pelas telas.
Use Ctrl+C em cada terminal para encerrar os processos que você iniciou.

### Outras portas

Se as portas estiverem ocupadas, escolha portas livres; não encerre processos alheios.
Exemplo, em dois terminais e com as mesmas pastas indicadas acima:

```bash
# Terminal 1, dentro de MedCare/src/backend:
SERVER_PORT=8081 mvn spring-boot:run

# Terminal 2, a partir da raiz do repositório:
MEDCARE_API_URL=http://127.0.0.1:8081 MEDCARE_FRONTEND_PORT=5501 python3 MedCare/src/frontend/dev.py
```

Nesse exemplo, abra `http://127.0.0.1:5501/assents/templates/index.html#pacientes`.
`MEDCARE_API_URL` é a origem HTTP local do backend, sem caminho. A porta do proxy
aceita inteiros de 1 a 65535. `assents/js/config.js` permanece com `/api`; não é
necessário editar JavaScript para trocar portas. O proxy escuta apenas em 127.0.0.1.

## Banco e persistência

A configuração normal é `jdbc:h2:file:./data/medcare;DB_CLOSE_ON_EXIT=FALSE`, usuário
`sa`, sem senha. **O caminho é relativo ao diretório de execução do backend**:
com o comando recomendado, o arquivo é `MedCare/src/backend/data/medcare.mv.db`.
Iniciar Maven de outra pasta pode criar outro `data/`; não confunda bases diferentes.
O schema é reaplicável, sem apagar tabelas/registros existentes.

Para validação isolada, use um caminho absoluto exclusivo e mantenha-o no reinício:

```bash
# Dentro de MedCare/src/backend, em Bash:
validacao_dir=$(mktemp -d /tmp/medcare-validacao-XXXXXX)
SPRING_DATASOURCE_URL="jdbc:h2:file:$validacao_dir/medcare;DB_CLOSE_ON_EXIT=FALSE" SERVER_PORT=8081 mvn spring-boot:run
# Depois de Ctrl+C, repita a última linha no mesmo shell para reabrir a mesma base.
```

Não aponte ensaios destrutivos para o banco de desenvolvimento. Não versione arquivos
H2, logs ou perfis de navegador. Os testes Java usam H2 **em memória**, isolado da
configuração normal; não precisam do backend nem do proxy em execução.

## Testes

Todos os comandos a partir da **raiz do repositório**:

```bash
mvn -f MedCare/src/backend/pom.xml test
node --test MedCare/src/frontend/tests/*.test.cjs
# Para saída detalhada de cada cenário, também é possível executar os arquivos diretamente:
for arquivo in MedCare/src/frontend/tests/*.test.cjs; do node "$arquivo" || exit 1; done
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s MedCare/src/frontend/tests -p 'test_*.py'
for arquivo in MedCare/src/frontend/assents/js/*.js; do node --check "$arquivo" || exit 1; done
git diff --check
```

## Entrega e limites

- Cadastro e transições usam regras de domínio e persistência real. Consultas e
  cirurgias compartilham validação de conflitos e bloqueio transacional no banco.
- Filtros e indicadores reutilizam Predicate/Function; relatórios integrados leem
  uma visão consistente do banco. O frontend exibe os valores da API.
- Emergências têm fluxo imediato e **não possuem intervalo de ocupação definido**;
  não bloqueiam agenda por duração. Não há duração artificial.
- O bloqueio único da agenda serializa gravações. SQL externo que contorne os
  serviços não participa desse protocolo.
- Realizadas por período conta apenas rotina/especializada concluídas, pela data
  registrada da consulta, não por data efetiva de conclusão. Indicadores integrados
  contam todas as situações por padrão, inclusive cancelamentos.
- Não há edição de horários, exclusão física de procedimentos ou autenticação para
  implantação pública. O ambiente e o proxy são locais/acadêmicos.

Contratos e detalhes: [backend](MedCare/src/backend/README.md) e
[frontend](MedCare/src/frontend/README.md).
Resultados e alcance da conferência: [validação da Sprint 3](MedCare/docs/validacao-sprint3.md).
