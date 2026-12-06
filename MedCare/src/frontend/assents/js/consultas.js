(function () {
  'use strict';
  const tela = document.getElementById('consultas');
  const $ = id => document.getElementById(`c-${id}`);
  const api = MedCareConsultas.criarApi(window.MEDCARE_API_URL);
  const nomes = { ROTINA: 'Rotina', ESPECIALIZADA: 'Especializada', EMERGENCIA: 'Emergência',
    AGENDADA: 'Agendada', CONFIRMADA: 'Confirmada', EM_ATENDIMENTO: 'Em atendimento',
    CONCLUIDA: 'Concluída', CANCELADA: 'Cancelada', NAO_COMPARECEU: 'Não compareceu',
    AGUARDANDO_AVALIACAO: 'Aguardando avaliação', CRITICA: 'Crítica', ALTA: 'Alta', MODERADA: 'Moderada', BAIXA: 'Baixa' };
  const acoes = { CONFIRMADA: 'Confirmar', EM_ATENDIMENTO: 'Iniciar atendimento',
    CONCLUIDA: 'Concluir', CANCELADA: 'Cancelar', NAO_COMPARECEU: 'Não compareceu' };
  let ocupado = false;
  let iniciado = false;
  let filtros = {};
  let emergencias = false;
  let periodo = null;
  let situacaoIndicador = '';
  let pacientes = new Map();
  let profissionais = new Map();

  function texto(id, valor, erro = false) {
    $(id).textContent = valor;
    $(id).classList.toggle('c-erro', erro);
  }
  function elemento(tag, valor) {
    const no = document.createElement(tag);
    no.textContent = valor == null ? '—' : valor;
    return no;
  }
  // Um bloqueio por módulo evita POST/PATCH duplicados e respostas concorrentes fora de ordem.
  async function executar(tarefa) {
    if (ocupado) return;
    ocupado = true;
    tela.setAttribute('aria-busy', 'true');
    const controles = [...tela.querySelectorAll('button, input, select, textarea')];
    const anteriores = controles.map(no => no.disabled);
    controles.forEach(no => { no.disabled = true; });
    try { await tarefa(); } catch (erro) { texto('mensagem', erro.message, true); }
    finally {
      ocupado = false;
      controles.forEach((no, i) => { no.disabled = anteriores[i]; });
      tela.querySelectorAll('[data-acao]').forEach(no => { no.disabled = false; });
      ajustarModalidade();
      tela.setAttribute('aria-busy', 'false');
    }
  }
  function ajustarModalidade() {
    tela.querySelectorAll('[data-modalidades]').forEach(grupo => {
      grupo.hidden = !grupo.dataset.modalidades.split(' ').includes($('modalidade').value);
      grupo.querySelectorAll('input, select, textarea').forEach(no => { no.disabled = grupo.hidden || ocupado; });
    });
  }
  function entradaAgora() {
    const agora = new Date();
    const local = new Date(agora.getTime() - agora.getTimezoneOffset() * 60000).toISOString();
    $('data').value = local.slice(0, 10);
    $('horario').value = local.slice(11, 19);
  }
  function mostrarRegistros(registros) {
    const linhas = document.createDocumentFragment();
    for (const registro of registros) {
      const linha = document.createElement('tr');
      const celulas = [
        `${nomes[registro.modalidade] || registro.modalidade}\n${registro.id}`,
        `${pacientes.get(registro.pacienteId) || registro.pacienteId}\n${profissionais.get(registro.medicoResponsavelId) || registro.medicoResponsavelId}`,
        `${registro.data} ${registro.horario}\nTérmino: ${registro.dataHoraFim || 'Não se aplica'}`,
        [registro.motivo, registro.especialidade, registro.observacoes].filter(Boolean).join('\n') || '—',
        `${nomes[registro.situacao] || registro.situacao}${registro.prioridade ? `\n${nomes[registro.prioridade]}` : ''}`
      ];
      celulas.forEach(valor => linha.append(elemento('td', valor)));
      const comandos = document.createElement('td');
      MedCareConsultas.transicoes(registro).forEach(destino => {
        const botao = elemento('button', acoes[destino]);
        botao.type = 'button'; botao.className = 'row-action'; botao.dataset.acao = destino;
        botao.disabled = ocupado;
        botao.addEventListener('click', () => executar(async () => {
          texto('mensagem', 'Alterando situação…');
          await api.alterar(registro.id, destino);
          texto('mensagem', 'Situação alterada com sucesso.');
          await atualizar();
        }));
        comandos.append(botao);
      });
      if (!comandos.childNodes.length) comandos.textContent = 'Sem ações disponíveis';
      linha.append(comandos); linhas.append(linha);
    }
    $('linhas').replaceChildren(linhas);
  }
  async function carregarLista() {
    texto('lista-status', 'Carregando atendimentos…');
    try {
      const registros = await api.listar(filtros, emergencias);
      mostrarRegistros(registros); // Só substitui os dados depois de uma resposta bem-sucedida.
      texto('lista-status', registros.length ? `${registros.length} registro(s) — ${emergencias ? 'emergências na ordem da API' : 'todos os atendimentos'}.` : 'Nenhum atendimento encontrado.');
    } catch (erro) { texto('lista-status', `${erro.message} A lista não foi atualizada; dados anteriores, se houver, foram mantidos.`, true); }
  }
  async function carregarModalidades() {
    texto('modalidades-status', 'Carregando quantidades…');
    try {
      const resultados = await api.modalidades(situacaoIndicador);
      $('modalidades').replaceChildren(...resultados.map(item => elemento('li', `${nomes[item.modalidade]}: ${item.quantidade}`)));
      texto('modalidades-status', `Situação: ${nomes[situacaoIndicador] || 'todas'}.`);
    } catch (erro) { texto('modalidades-status', `${erro.message} Contagens não atualizadas.`, true); }
  }
  async function carregarRealizadas() {
    if (!periodo) return;
    texto('realizadas-status', 'Carregando consultas realizadas…');
    try {
      const resultado = await api.realizadas(periodo);
      texto('realizadas', `${resultado.quantidade} consulta(s) realizada(s) de ${resultado.dataInicial} a ${resultado.dataFinal}.`);
      texto('realizadas-status', 'Indicador atualizado.');
    } catch (erro) { texto('realizadas-status', `${erro.message} Indicador não atualizado.`, true); }
  }
  async function carregarCatalogos() {
    texto('catalogos-status', 'Carregando pacientes e profissionais…');
    const resultados = await Promise.allSettled([api.pacientes(), api.profissionais()]);
    const mensagens = [];
    resultados.forEach((resultado, indice) => {
      const tipo = indice === 0 ? 'pacientes' : 'profissionais';
      if (resultado.status === 'rejected') {
        mensagens.push(`${tipo}: ${resultado.reason.message} Informe um ID real ou tente atualizar novamente.`);
        return;
      }
      const itens = resultado.value;
      const mapa = new Map(itens.map(item => [item.id, `${item.nome} (${item.id})`]));
      if (indice === 0) pacientes = mapa; else profissionais = mapa;
      $(tipo).replaceChildren(...itens.map(item => {
        const opcao = elemento('option', `${item.nome}${item.especialidade ? ` · ${item.especialidade}` : ''}`);
        opcao.value = item.id; return opcao;
      }));
      if (!itens.length) mensagens.push(`Nenhum cadastro de ${tipo} na API. Cadastre no módulo responsável antes de salvar.`);
    });
    texto('catalogos-status', mensagens.join(' ') || 'Sugestões de pacientes e profissionais carregadas da API.', resultados.some(r => r.status === 'rejected'));
  }
  async function atualizar() {
    await Promise.all([carregarLista(), carregarModalidades(), carregarRealizadas()]);
  }
  $('novo').addEventListener('click', () => { $('cadastro').open = true; $('modalidade').focus(); });
  $('modalidade').addEventListener('change', () => {
    ajustarModalidade();
    if ($('modalidade').value === 'EMERGENCIA') entradaAgora();
  });
  $('form').addEventListener('reset', () => setTimeout(ajustarModalidade, 0));
  $('form').addEventListener('submit', evento => {
    evento.preventDefault();
    const campos = Object.fromEntries(new FormData($('form')));
    executar(async () => {
      const dados = MedCareConsultas.cadastro(campos);
      texto('mensagem', 'Salvando atendimento…');
      const salvo = await api.cadastrar(dados);
      $('form').reset();
      texto('mensagem', `Atendimento ${salvo.id} salvo com sucesso. A listagem respeita os filtros aplicados.`);
      await atualizar();
    });
  });
  $('filtros').addEventListener('submit', evento => {
    evento.preventDefault();
    executar(async () => {
      filtros = { pacienteId: $('f-paciente').value.trim(), medicoResponsavelId: $('f-profissional').value.trim(), situacao: $('f-situacao').value };
      emergencias = $('visao').value === 'emergencias';
      await carregarLista();
    });
  });
  $('limpar').addEventListener('click', () => executar(async () => {
    $('filtros').reset(); filtros = {}; emergencias = false; await carregarLista();
  }));
  $('atualizar').addEventListener('click', () => executar(async () => { await carregarCatalogos(); await atualizar(); }));
  $('periodo').addEventListener('submit', evento => {
    evento.preventDefault();
    executar(async () => {
      periodo = { dataInicial: $('dataInicial').value, dataFinal: $('dataFinal').value };
      await carregarRealizadas();
    });
  });
  $('modalidades-form').addEventListener('submit', evento => {
    evento.preventDefault();
    executar(async () => { situacaoIndicador = $('indicador-situacao').value; await carregarModalidades(); });
  });
  entradaAgora();
  $('dataInicial').value = `${$('data').value.slice(0, 7)}-01`;
  $('dataFinal').value = $('data').value;
  periodo = { dataInicial: $('dataInicial').value, dataFinal: $('dataFinal').value };
  ajustarModalidade();
  function iniciar() {
    if (window.location.hash !== '#consultas' || iniciado) return;
    iniciado = true;
    executar(async () => { await carregarCatalogos(); await atualizar(); });
  }
  window.addEventListener('hashchange', iniciar);
  iniciar();
})();
