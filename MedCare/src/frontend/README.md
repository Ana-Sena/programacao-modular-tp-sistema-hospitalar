# MedCare — frontend

HTML, CSS e JavaScript puro, sem dependências ou etapa de build. A navegação por
hash e os estilos existentes foram preservados. Pacientes, profissionais, consultas,
emergências, internações, quartos, histórico, salas, cirurgias e atendimentos
integrados consultam a API, sem dados demonstrativos.

## Executar localmente

Requisitos: Python 3.9+; Node 20+ para testes. Backend: JDK 21+ e Maven 3.6.3+.
O [guia principal](../../../README.md) reúne execução, banco e testes.

Na raiz do repositório, com Python disponível:

```bash
python3 MedCare/src/frontend/dev.py
```

Abra **http://127.0.0.1:5500/assents/templates/index.html#consultas**.
O backend deve estar disponível separadamente em `http://127.0.0.1:8080`.
Para iniciá-lo manualmente, em outro terminal (Java compatível e Maven):

```bash
cd MedCare/src/backend
mvn spring-boot:run
```

Para usar backend na 8081 (iniciado com SERVER_PORT=8081) e proxy na 5501:

```bash
MEDCARE_API_URL=http://127.0.0.1:8081 MEDCARE_FRONTEND_PORT=5501 python3 MedCare/src/frontend/dev.py
```

No exemplo de portas alternativas, abra `http://127.0.0.1:5501/assents/templates/index.html`.

`assents/js/config.js` define a base HTTP do cliente como `/api`. O proxy de
`dev.py` encaminha esse prefixo à origem local configurada, mantendo a mesma
origem no navegador, sem mudanças de CORS no backend. Ele escuta somente em
127.0.0.1, na porta 5500 por padrão (ou MEDCARE_FRONTEND_PORT), e encaminha as rotas hospitalares GET/POST/PATCH usadas pelas telas.
É uma ferramenta local, não um servidor de produção. Não abra o HTML via `file://`
para usar a integração: isso não disponibiliza o proxy.

## Funcionalidades

- Cadastro de ROTINA, ESPECIALIZADA e EMERGENCIA em `POST /consultas`.
  Consultas exigem término (`dataHoraFim`), sem duração automática. Datas e
  horários são locais, sem conversão para UTC. Emergências registram data/hora
  de entrada (preenchidas com o instante local ao selecionar a modalidade),
  prioridade e responsáveis; não exigem término, confirmação ou agendamento prévio.
- Sugestões de IDs reais por `GET /pacientes` e `GET /profissionais`. O valor
  enviado é o ID, não o nome. Campos também permitem digitar um ID real.
  Lista vazia ou integração indisponível é informada, sem cadastros fictícios.
- `GET /consultas` com filtros combinados `pacienteId`, `medicoResponsavelId`
  e `situacao`; botão para limpar. A opção “Emergências por prioridade” consulta
  `GET /consultas/emergencias` e preserva exatamente a ordem retornada.
- Ações por modalidade/situação em `PATCH /consultas/{id}/situacao`. A API valida
  conflitos, compatibilidade e transições; a tela mostra sua mensagem de erro.
- Indicadores de `/consultas/indicadores/realizadas` e
  `/consultas/indicadores/por-modalidade`, sem recalcular no cliente.
  O período é inclusivo e usa a data da consulta, pois ainda não existe data
  efetiva de realização. Sem situação, a contagem por modalidade inclui todas.
  Indicadores têm filtros próprios, independentes da listagem.
- Carregamento, ausência de resultados, sucesso e falhas em português. Enquanto
  há requisições, os controles do módulo são bloqueados para evitar duplicação.
  Rejeições mantêm formulário e listagem; falha na atualização mantém os dados
  anteriores e informa que não foram atualizados. “Atualizar dados” permite tentar
  novamente e recarregar cadastros, lista e indicadores.

O transporte HTTP de `consulta-api.js` é compartilhado por `hospital-api.js` e
`app.js`; todos usam `config.js` (`/api`). `consultas.js` controla somente
`#consultas`; `hospital.js` controla profissionais, cirurgias/salas e atendimentos. Dados e mensagens são renderizados por `textContent`,
sem HTML vindo da API. Não se utiliza localStorage ou fonte paralela de registros.

## Limitações e integração

Os módulos são persistidos pelo backend no H2 existente. O frontend não utiliza
localStorage como banco e não cria dados de exemplo. A execução pelo navegador
e o reinício real com H2 temporário foram verificados na etapa 8, sem tocar no banco
de desenvolvimento. Veja o [relatório](../../docs/validacao-sprint3.md).

A seleção de cirurgiões usa `tipo: "cirurgiao"` retornado pela API de profissionais.
Esse campo foi acrescentado à resposta, preservando os campos anteriores. A categoria
vem da subclasse reconstruída pelo JDBC; nome ou especialidade não provam habilitação.

## Telas conectadas na etapa 7

- Profissionais: lista as categorias reais e cadastra com nome, registro, tipo e
  especialidade obrigatória para especialista/cirurgião. Sem edição/exclusão.
- Cirurgias e salas: cadastro/listagem de salas; agendamento por ID inteiro positivo
  com paciente, cirurgião habilitado e sala selecionados da API; intervalo previsto,
  descrição, tipo e observações. Não envia situação nem datas efetivas no cadastro.
  Consulta os detalhes pelo ID e oferece iniciar/concluir/cancelar conforme a situação.
- Atendimentos: consulta `/atendimentos`, combinando paciente, profissional,
  modalidade e situação; as opções de situação acompanham a modalidade. A identidade
  de uma linha é modalidade + ID. Indicadores por modalidade e profissional vêm
  dos endpoints integrados, incluindo zeros e todas as situações. Os filtros da
  listagem não alteram os indicadores. Realizadas por período permanece em Consultas.
- Quartos/internações: payload explícito de capacidade (UTI/apartamento: 1), alta
  pela data local, recarga de listas, vagas e indicadores após entrada/alta.
- Todos os formulários hospitalares capturam suas referências antes do await,
  bloqueiam envio duplicado e mantêm o preenchimento em rejeições. Se a gravação
  funcionar e a recarga falhar, a mensagem informa que não se deve repetir o cadastro.
  Navegar novamente ou usar Atualizar dados consulta a API; rascunhos são preservados.

## Verificação sem servidores

Requer Node.js 20+ e Python 3; não precisa instalar pacotes:

```bash
node --test MedCare/src/frontend/tests/*.test.cjs
node --check MedCare/src/frontend/assents/js/app.js
node --check MedCare/src/frontend/assents/js/config.js
node --check MedCare/src/frontend/assents/js/consulta-api.js
node --check MedCare/src/frontend/assents/js/consultas.js
node --check MedCare/src/frontend/assents/js/hospital-api.js
node --check MedCare/src/frontend/assents/js/hospital.js
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s MedCare/src/frontend/tests -p 'test_*.py'
```

Os testes JavaScript usam transporte simulado e um DOM mínimo para testar
payloads, rotas, erros, transições, bloqueio de duplicações, preservação e
atualização da listagem. Os testes Python simulam o transporte do proxy, sem abrir
porta ou iniciar backend. Não substituem validação visual e funcional no navegador,
executada separadamente na etapa 8 e descrita no relatório.

## Roteiro manual para repetir a validação

Use dados fictícios e banco temporário exclusivo ao repetir estes cenários:

1. Abra Pacientes, Profissionais e Quartos. Cadastre um paciente, um clínico,
   especialista e cirurgião. Confira obrigatoriedade de especialidade e mensagens
   da API. Cadastre UTI/apartamento e enfermaria: confira capacidade 1 e configurável.
2. Registre internação e alta. Confira lista, histórico, disponibilidade e indicadores;
   teste a data de alta perto da meia-noite local. Em rejeição, confira formulário mantido.
3. Cadastre sala e agende cirurgia usando seleções reais, sem digitar UUIDs. Teste
   início/fim inválidos, ID repetido e conflitos de sala, paciente e cirurgião,
   inclusive com consultas. Confira mensagens e preenchimento preservado.
4. Consulte o procedimento, inicie e conclua. Em outros registros, cancele antes
   e durante o procedimento. Confira ações disponíveis, datas efetivas e listagem.
5. Cadastre rotina, especializada e emergência em Consultas. Confira seleção de
   responsáveis, especialidade, prioridade e transições. Verifique realizadas por
   período e emergências em ordem de prioridade, preservando o fluxo existente.
6. Em Atendimentos, combine os quatro filtros, limpe e teste busca sem resultados.
   Confira situações específicas por modalidade e indicadores (incluindo profissional
   sem registros). Alterne telas após cadastros para conferir atualização dos catálogos.
7. Interrompa a API e tente salvar/atualizar. Confira erro, rascunhos e dados anteriores
   preservados. Clique duas vezes em salvar para verificar bloqueio. Reinicie a API
   e confira persistência real, sem dados demonstrativos ou fallback local.
8. Confira navegação, rolagem, teclado, campos obrigatórios e layout em desktop e
   dispositivo estreito. A validação registrada cobriu Chrome desktop e viewport de 390px;
   outros navegadores e aparelhos físicos não foram conferidos.
