(function () {
  'use strict';
  const core = MedCareHospital;
  const api = core.criarApi(window.MEDCARE_API_URL);
  const $ = id => document.getElementById(id);
  const ocupadas = new Set();
  let pacientes = [], profissionais = [], salas = [], filtros = {};
  const nomes = { clinicoGeral: 'Clínico geral', especialista: 'Especialista', cirurgiao: 'Cirurgião',
    ROTINA: 'Rotina', ESPECIALIZADA: 'Especializada', EMERGENCIA: 'Emergência', CIRURGIA: 'Cirurgia',
    AGENDADA: 'Agendada', CONFIRMADA: 'Confirmada', EM_ATENDIMENTO: 'Em atendimento', CONCLUIDA: 'Concluída',
    CANCELADA: 'Cancelada', NAO_COMPARECEU: 'Não compareceu', AGUARDANDO_AVALIACAO: 'Aguardando avaliação',
    AGENDADO: 'Agendado', EM_ANDAMENTO: 'Em andamento', CONCLUIDO: 'Concluído', CANCELADO: 'Cancelado' };
  function no(tag, texto) { const item = document.createElement(tag); item.textContent = texto ?? '—'; return item; }
  function mensagem(id, texto, erro = false) { $(id).textContent = texto; $(id).classList.toggle('error', erro); }
  function nome(itens, id) { return itens.find(item => item.id === id)?.nome || id; }
  function selecionar(id, itens, rotulo, vazio = 'Selecione') {
    const anterior = $(id).value;
    const primeira = no('option', vazio); primeira.value = '';
    $(id).replaceChildren(primeira, ...itens.map(item => { const opcao = no('option', rotulo(item)); opcao.value = item.id; return opcao; }));
    $(id).value = itens.some(item => item.id === anterior) ? anterior : '';
  }
  function tabela(id, registros, colunas, acoes) {
    const linhas = registros.map(registro => {
      const linha = document.createElement('tr');
      colunas(registro).forEach(valor => linha.append(no('td', valor)));
      if (acoes) { const celula = document.createElement('td'); acoes(registro, celula); linha.append(celula); }
      if (registro.modalidade) linha.dataset.chave = `${registro.modalidade}:${registro.id}`;
      return linha;
    });
    if (!linhas.length) {
      const linha = document.createElement('tr'), celula = no('td', 'Nenhum registro encontrado.');
      celula.colSpan = 8; celula.className = 'empty'; linha.append(celula); linhas.push(linha);
    }
    $(id).replaceChildren(...linhas);
  }
  function botao(celula, titulo, tarefa) {
    const item = no('button', titulo); item.type = 'button'; item.className = 'row-action';
    item.addEventListener('click', tarefa); celula.append(item);
  }
  async function executar(secao, tarefa) {
    if (ocupadas.has(secao)) return;
    ocupadas.add(secao);
    const controles = [...$(secao).querySelectorAll('button, input, select, textarea')];
    const anteriores = controles.map(item => item.disabled);
    controles.forEach(item => { item.disabled = true; });
    $(secao).setAttribute('aria-busy', 'true');
    try { await tarefa(); }
    catch (erro) { mensagem(`${secao}-status`, `${erro.message} Os dados anteriores foram mantidos.`, true); }
    finally {
      controles.forEach((item, i) => { item.disabled = anteriores[i]; });
      ocupadas.delete(secao); $(secao).setAttribute('aria-busy', 'false'); ajustarProfissional();
    }
  }
  function ajustarProfissional() { $('pro-especialidade').required = $('pro-tipo').value !== 'clinicoGeral'; }
  async function carregarProfissionais() {
    const registros = await api.profissionais(); profissionais = registros;
    tabela('pro-linhas', registros, p => [p.nome, nomes[p.tipo] || 'Categoria não informada', p.registroProfissional,
      p.especialidade, p.telefone, p.email]);
  }
  async function catalogos() {
    const dados = await Promise.all([api.pacientes(), api.profissionais(), api.salas()]);
    [pacientes, profissionais, salas] = dados;
    selecionar('cir-pacienteId', pacientes, p => `${p.nome} · ${p.cpf}`);
    selecionar('cir-cirurgiaoId', profissionais.filter(p => p.tipo === 'cirurgiao'), p => `${p.nome} · ${p.especialidade} · ${p.registroProfissional}`);
    selecionar('cir-salaId', salas, s => `${s.numero} · ${s.id}`);
    selecionar('a-pacienteId', pacientes, p => `${p.nome} · ${p.cpf}`, 'Todos');
    selecionar('a-medicoResponsavelId', profissionais, p => `${p.nome} · ${p.registroProfissional}`, 'Todos');
    mensagem('cir-catalogos', !pacientes.length || !salas.length || !profissionais.some(p => p.tipo === 'cirurgiao')
      ? 'Cadastre pacientes, cirurgiões habilitados e salas antes de agendar.' : 'Cadastros atualizados da API.');
    tabela('s-linhas', salas, s => [s.id, s.numero, s.andar]);
  }
  function detalhe(p) {
    const dados = [ ['Procedimento', p.id], ['Paciente', nome(pacientes, p.pacienteId)],
      ['Cirurgião', nome(profissionais, p.cirurgiaoId)], ['Sala', salas.find(s => s.id === p.salaId)?.numero || p.salaId],
      ['Descrição', p.descricao], ['Tipo', p.tipo], ['Situação', nomes[p.situacao]], ['Início previsto', p.dataHoraPrevista],
      ['Fim previsto', p.dataHoraFimPrevista], ['Início efetivo', p.dataHoraInicio], ['Fim efetivo', p.dataHoraFim],
      ['Observações pré-operatórias', p.observacoesPreOperatorias], ['Observações pós-operatórias', p.observacoesPosOperatorias] ];
    $('cir-detalhes-conteudo').replaceChildren(...dados.map(([chave, valor]) => no('p', `${chave}: ${valor ?? '—'}`)));
    $('cir-detalhes').open = true;
  }
  async function carregarCirurgias() {
    await catalogos();
    const registros = await api.cirurgias();
    tabela('cir-linhas', registros, p => [ `${p.id} · ${p.descricao}`, `${nome(pacientes, p.pacienteId)} / ${nome(profissionais, p.cirurgiaoId)}`,
      salas.find(s => s.id === p.salaId)?.numero || p.salaId, `${p.dataHoraPrevista} — ${p.dataHoraFimPrevista}`, nomes[p.situacao] || p.situacao ], (p, celula) => {
      botao(celula, 'Consultar', () => executar('cirurgias', async () => {
        mensagem('cirurgias-status', 'Consultando procedimento…'); detalhe(await api.cirurgia(p.id)); mensagem('cirurgias-status', 'Procedimento consultado.');
      }));
      core.transicoes(p.situacao).forEach(situacao => botao(celula, { EM_ANDAMENTO: 'Iniciar', CONCLUIDO: 'Concluir', CANCELADO: 'Cancelar' }[situacao],
        () => executar('cirurgias', () => core.salvar({ form: celula, operacao: async () => detalhe(await api.alterarCirurgia(p.id, situacao)),
          atualizar: carregarCirurgias, mensagem: (m, e) => mensagem('cirurgias-status', m, e), sucesso: 'Situação atualizada.' }))));
    });
  }
  function ajustarSituacoes() {
    const anterior = $('a-situacao').value, valores = core.situacoes($('a-modalidade').value);
    const todas = no('option', 'Todas'); todas.value = '';
    $('a-situacao').replaceChildren(todas, ...valores.map(valor => { const opcao = no('option', nomes[valor]); opcao.value = valor; return opcao; }));
    $('a-situacao').value = valores.includes(anterior) ? anterior : '';
  }
  async function carregarAtendimentos() {
    mensagem('a-lista-status', 'Carregando atendimentos…');
    try {
      const registros = await api.atendimentos(filtros);
      tabela('a-linhas', registros, a => [`${nomes[a.modalidade]} · ${a.id}`, nome(pacientes, a.pacienteId),
        nome(profissionais, a.medicoResponsavelId), `${a.dataHoraInicio} — ${a.dataHoraFim || 'Sem término previsto'}`, nomes[a.situacao] || a.situacao]);
      mensagem('a-lista-status', registros.length ? `${registros.length} atendimento(s).` : 'Nenhum atendimento encontrado.');
    } catch (erro) { mensagem('a-lista-status', `${erro.message} A listagem anterior foi mantida.`, true); }
  }
  async function carregarIndicadores() {
    mensagem('a-indicadores-status', 'Carregando indicadores…');
    try {
      const [modalidades, equipe] = await Promise.all([api.porModalidade(), api.porProfissional()]);
      $('a-modalidades').replaceChildren(...modalidades.map(m => no('li', `${nomes[m.modalidade]}: ${m.quantidade}`)));
      $('a-profissionais').replaceChildren(...(equipe.length ? equipe.map(p => no('li', `${p.nome} (${p.profissionalId}): ${p.quantidade}`)) : [no('li', 'Nenhum profissional cadastrado.')]));
      mensagem('a-indicadores-status', 'Indicadores atualizados pela API.');
    } catch (erro) { mensagem('a-indicadores-status', `${erro.message} Indicadores não atualizados.`, true); }
  }
  function ligarFormulario(id, secao, construir, gravar, atualizar) {
    $(id).addEventListener('submit', evento => {
      evento.preventDefault();
      const form = evento.currentTarget; // A referência do evento não sobrevive ao await.
      const dados = Object.fromEntries(new FormData(form));
      executar(secao, () => core.salvar({ form, operacao: () => gravar(construir(dados)), atualizar,
        mensagem: (m, e) => mensagem(`${secao}-status`, m, e) }));
    });
  }
  ligarFormulario('pro-form', 'profissionais', core.profissional, api.cadastrarProfissional, async () => {
    await carregarProfissionais(); window.dispatchEvent(new Event('medcare:cadastros'));
  });
  ligarFormulario('s-form', 'cirurgias', core.sala, api.cadastrarSala, carregarCirurgias);
  ligarFormulario('cir-form', 'cirurgias', core.cirurgia, api.cadastrarCirurgia, carregarCirurgias);
  $('pro-tipo').addEventListener('change', ajustarProfissional);
  $('a-modalidade').addEventListener('change', ajustarSituacoes);
  $('a-filtros').addEventListener('submit', evento => {
    evento.preventDefault(); filtros = Object.fromEntries(new FormData(evento.currentTarget));
    executar('atendimentos', carregarAtendimentos);
  });
  $('a-limpar').addEventListener('click', () => { $('a-filtros').reset(); ajustarSituacoes(); filtros = {}; executar('atendimentos', carregarAtendimentos); });
  async function atualizar(secao) {
    mensagem(`${secao}-status`, 'Carregando dados…');
    if (secao === 'profissionais') await carregarProfissionais();
    if (secao === 'cirurgias') await carregarCirurgias();
    if (secao === 'atendimentos') { await catalogos(); await Promise.all([carregarAtendimentos(), carregarIndicadores()]); }
    mensagem(`${secao}-status`, 'Consulta à API finalizada.');
  }
  ['profissionais', 'cirurgias', 'atendimentos'].forEach(secao => {
    $(`${secao}-atualizar`).addEventListener('click', () => executar(secao, () => atualizar(secao)));
  });
  function navegar() { const secao = window.location.hash.slice(1); if (['profissionais', 'cirurgias', 'atendimentos'].includes(secao)) executar(secao, () => atualizar(secao)); }
  ajustarProfissional(); ajustarSituacoes();
  window.addEventListener('hashchange', navegar); navegar();
})();
