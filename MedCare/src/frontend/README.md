# MedCare — frontend

HTML, CSS e JavaScript puro, sem dependências ou etapa de build. A navegação por
hash e os estilos existentes foram preservados. Apenas Consultas e emergências
estão conectadas nesta etapa; as outras telas continuam demonstrativas.

## Executar localmente

Na raiz do repositório, com Python 3 disponível:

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

Para apontar o frontend para outra porta local da API:

```bash
MEDCARE_API_URL=http://127.0.0.1:8081 python3 MedCare/src/frontend/dev.py
```

`assents/js/config.js` define a base HTTP do cliente como `/api`. O proxy de
`dev.py` encaminha esse prefixo à origem local configurada, mantendo a mesma
origem no navegador, sem mudanças de CORS no backend. Ele escuta somente em
127.0.0.1:5500 e encaminha consultas e leitura de pacientes/profissionais.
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

As chamadas HTTP ficam centralizadas em `consulta-api.js`; `consultas.js` controla
somente a seção `#consultas`. Dados e mensagens são renderizados por `textContent`,
sem HTML vindo da API. Não se utiliza localStorage ou fonte paralela de registros.

## Limitações e integração

Todos os registros ainda estão em memória e **serão perdidos ao reiniciar o
backend**. A configuração do banco continua com Ana. Profissionais e pacientes
já têm endpoints, mas precisam de cadastros reais na API; suas telas demonstrativas
não criam esses registros. Especialidade permanece validada pelo backend.
Cirurgias não compartilham o armazenamento e não estão incluídas. Nenhum contrato
ou arquivo do backend foi alterado nesta etapa.

## Verificação sem servidores

Requer Node.js 20+ e Python 3; não precisa instalar pacotes:

```bash
node --test MedCare/src/frontend/tests/*.test.cjs
node --check MedCare/src/frontend/assents/js/app.js
node --check MedCare/src/frontend/assents/js/config.js
node --check MedCare/src/frontend/assents/js/consulta-api.js
node --check MedCare/src/frontend/assents/js/consultas.js
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s MedCare/src/frontend/tests -p 'test_*.py'
```

Os testes JavaScript usam transporte simulado e um DOM mínimo para testar
payloads, rotas, erros, transições, bloqueio de duplicações, preservação e
atualização da listagem. Os testes Python simulam o transporte do proxy, sem abrir
porta ou iniciar backend. Não substituem validação visual e funcional no navegador,
que não foi executada nesta etapa.

## Roteiro manual

1. Com backend e proxy iniciados por você, disponha de pacientes e profissionais
   cadastrados na API. Abra Consultas e confira as sugestões de IDs reais.
2. Cadastre rotina com motivo, início e término; confira sucesso e listagem.
   Cadastre especializada com a especialidade real do profissional. Teste uma
   incompatível e confira a mensagem sem registro parcial nem limpeza do formulário.
3. Tente outro atendimento sobreposto com o mesmo profissional ou paciente:
   deve aparecer o conflito, mantendo os dados. Teste um consecutivo, permitido.
4. Combine paciente, profissional e situação; teste um ID válido sem resultados
   e “Limpar filtros”. Confira que a lista volta a mostrar os registros.
5. Confirme uma consulta, inicie e conclua. Confira as ações disponíveis em cada
   etapa. Em outro registro, teste cancelar ou não comparecimento.
6. Cadastre emergências com prioridades diferentes e entradas distintas. Selecione
   “Emergências por prioridade” e aplique: confira CRITICA, ALTA, MODERADA, BAIXA
   e desempates por entrada/ID. Inicie uma emergência diretamente, sem confirmar.
7. Selecione um período que inclua consultas concluídas, confira realizadas e
   contagens por modalidade. Teste período invertido, período vazio de resultados
   e filtro de situação da contagem. Emergências não entram em “realizadas”.
8. Interrompa a API e tente atualizar: confira erro e preservação dos dados
   anteriores. Reinicie e atualize: o armazenamento em memória estará vazio.
