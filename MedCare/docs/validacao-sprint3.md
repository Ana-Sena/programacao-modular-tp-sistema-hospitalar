# Validação integrada — Sprint 3

Data: 07/12/2026. Branch `sprint3`, inicialmente sem alterações locais. Não houve
commit, push, troca de branch, merge ou acesso ao H2 de desenvolvimento.
Não foi encontrado enunciado separado da Sprint 3; a referência foi a lista de
requisitos solicitada, os contratos/READMEs e a documentação de modelos existente.

## Ambiente e isolamento

- Java 25.0.4 (target 21), Maven 3.6.3, Python 3.13.9, Node 24.21.0, Chrome 158.
- Backend: porta livre 60991; proxy: 45777. Ambos iniciados exclusivamente para o ensaio.
- H2: `jdbc:h2:file:/tmp/medcare-sprint3-5ira2zve/banco/medcare;DB_CLOSE_ON_EXIT=FALSE`,
  definido por `SPRING_DATASOURCE_URL`, sem alterar `application.properties`.
- Chrome headless com perfil temporário próprio, automação de formulários e botões
  via CDP; páginas reais em `/assents/templates/index.html` atravessaram `/api`, proxy,
  Spring e H2. Leituras HTTP adicionais confirmaram os resultados, sem substituir a UI.
- Somente dados fictícios: 4 pacientes, 5 profissionais (três categorias), 3 quartos,
  3 internações, 2 salas, 3 cirurgias e 7 consultas/emergências.
- Banco, perfis, snapshots JSON, scripts exploratórios e capturas ficaram em `/tmp`,
  fora do repositório. Os processos próprios foram encerrados ao final.

## Cenários efetivamente executados

| Cenário | Resultado |
| --- | --- |
| Pacientes e profissionais das três categorias | Cadastros pela interface, listagens/seleções atualizadas; categoria usada para selecionar cirurgiões |
| UTI, apartamento e enfermaria | Capacidades persistidas 1, 1 e 2, respectivamente |
| Internações | Entradas; tentativas em UTI/enfermaria lotadas por aba com seleção antiga rejeitadas; paciente já internado rejeitado; preenchimento mantido |
| Alta, vagas, histórico e indicadores | Altas registradas; seleções de quartos, vagas e histórico atualizados; permaneceu uma internação ativa para conferir no reinício |
| Salas/cirurgias | Cadastro, detalhes, início/conclusão, cancelamento antes e depois do início; datas efetivas e situações conferidas |
| Agenda | Conflitos de sala, paciente e profissional entre cirurgias; consulta × cirurgia nas duas ordens, por paciente e profissional; sem gravação extra |
| Consultas | Rotina, especializada, rejeição por especialidade incompatível mantendo formulário, confirmação/início/conclusão |
| Emergências | Quatro prioridades ordenadas CRITICA, ALTA, MODERADA, BAIXA; início direto; término permaneceu null |
| Transição inválida | Aba desatualizada tentou iniciar cirurgia já concluída: mensagem de rejeição da API na interface |
| Filtros integrados | Paciente + profissional + modalidade + situação combinados; busca vazia; limpar filtros restaurou dez atendimentos |
| Indicadores | Por modalidade: 2 rotina, 1 especializada, 4 emergências, 3 cirurgias; por profissional incluiu zeros; realizadas em dezembro: 1 consulta |
| Duplicação e campos obrigatórios | Rede com latência simulada no navegador, dois envios imediatos: somente um profissional cadastrado; controles bloqueados; formulário vazio inválido |
| API indisponível/recuperada | Backend parado: proxy retornou 502, erro em português, formulário/listagem preservados; atualizar após reinício recuperou dados |
| Navegação/layout | Links entre módulos; desktop 1440×1000 e viewport 390×844; formulário estreito sem campos cortados, tabelas com rolagem própria |
| Console | Nenhuma exceção JavaScript ou console.error nos fluxos monitorados; respostas HTTP 400/409/502 esperadas nos cenários de rejeição/indisponibilidade |

O ensaio de alta inicialmente selecionou a primeira linha da API, que é ordenada
por histórico, e não o paciente pretendido. A automação foi corrigida para localizar
pelo ID do paciente; disponibilidade e histórico foram reconferidos. Isso não era
um defeito da aplicação e não motivou alteração de código de negócio.

## Reinício real

A primeira JVM (PID 299715, launcher 299365) foi encerrada. Um novo launcher
(305879) iniciou outra JVM (305963) no **mesmo arquivo H2**. Foram comparadas
integralmente 12 respostas antes/depois: pacientes, profissionais, quartos,
internações, salas, cirurgias, consultas, atendimentos, indicadores de quartos,
por profissional, por modalidade e realizadas por período. Todas iguais.

IDs, associações, situações, datas previstas/efetivas, ocupação e indicadores foram
preservados, sem perdas ou duplicação pela reaplicação do schema. Houve também
reload real da página e conferência das listas, detalhes cirúrgicos e histórico.
Não se tratou de novas instâncias de serviço dentro da mesma JVM.

## Correção e documentação

- `dev.py` passou a aceitar `MEDCARE_FRONTEND_PORT` (padrão 5500), necessário para
  validar em porta livre sem interferir em processos existentes. Há teste de
  regressão para porta alternativa e valores inválidos; a porta alternativa foi
  utilizada no ensaio real.
- READMEs unificados: requisitos, pastas de execução, proxy obrigatório, outras
  portas, caminho relativo do H2, testes e limites reais. Removidas orientações
  antigas de servidor estático, mapas em memória e reinício ainda não verificado.
- Não foi necessário alterar regras de negócio, persistência, agenda ou telas.

## Comandos e resultados

A partir da raiz, salvo indicação em contrário:

```bash
mvn -o -f MedCare/src/backend/pom.xml test
for arquivo in MedCare/src/frontend/tests/*.test.cjs; do node "$arquivo" || exit 1; done
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s MedCare/src/frontend/tests -p 'test_*.py'
for arquivo in MedCare/src/frontend/assents/js/*.js; do node --check "$arquivo" || exit 1; done
git diff --check
```

- Suíte Java final: **229 aprovados**, 0 falhas, 0 erros, 0 ignorados.
- JavaScript: **16 cenários aprovados**, nos cinco arquivos, sem falhas/ignorados.
- Python/proxy: **5 testes aprovados**, sem falhas.
- Sintaxe JavaScript/Python, referências HTML e `git diff --check`: sem erros.

Inicialização real equivalente aos comandos usados pelo launcher temporário:

```bash
# Dentro de MedCare/src/backend:
SPRING_DATASOURCE_URL='jdbc:h2:file:/tmp/medcare-sprint3-5ira2zve/banco/medcare;DB_CLOSE_ON_EXIT=FALSE' SERVER_PORT=60991 SPRING_H2_CONSOLE_ENABLED=false mvn -o spring-boot:run
# Na raiz, outro terminal:
MEDCARE_API_URL=http://127.0.0.1:60991 MEDCARE_FRONTEND_PORT=45777 python3 MedCare/src/frontend/dev.py
```

Para repetir, escolha seu próprio diretório temporário e portas livres. Os scripts
exploratórios de CDP não foram incorporados como infraestrutura de testes do projeto.

## Conclusão e alcance

Pronta para entrega no escopo validado da Sprint 3, sem bloqueio funcional encontrado.
A aprovação final e o commit permanecem com a equipe. Limites preservados:

- Emergências não têm intervalo de ocupação; não há duração artificial nem reserva
  de agenda baseada em duração para elas.
- Realizadas usa a data registrada da consulta; indicadores integrados incluem todas
  as situações por padrão. Cirurgias concluídas continuam ocupando o intervalo
  registrado, conforme a regra existente.
- O bloqueio da agenda é global; SQL que contorne os serviços não participa dele.
- Não foram testados outros navegadores, aparelhos físicos, carga prolongada ou
  implantação pública. Chrome headless/viewport móvel não equivalem a aparelho físico.
- Java 21 é o target do projeto, mas a execução desta validação utilizou JDK 25.
