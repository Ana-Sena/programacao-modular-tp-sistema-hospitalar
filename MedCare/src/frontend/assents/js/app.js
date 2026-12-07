// Pacientes, internações, quartos e histórico conectados à API do MedCare.
// Navegação compartilhada entre telas; a integração de consultas fica em consultas.js.
(function () {
  'use strict';

  const API = window.MEDCARE_API_URL;
  const core = MedCareHospital;
  const cliente = core.criarApi(API);
  const screens = document.querySelectorAll('.screen');
  const links = document.querySelectorAll('nav a');
  const state = { pacientes: [], quartos: [], internacoes: [], profissionais: [], consultas: [], indicadores: null, filtroQuartos: 'todos' };

  function escapeHtml(value) {
    return String(value ?? '').replace(/[&<>"']/g, char => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    })[char]);
  }

  function dataPt(data) {
    if (!data) return '—';
    return new Date(`${data}T00:00:00`).toLocaleDateString('pt-BR');
  }

  function enderecoLinha(endereco) {
    return [endereco.logradouro, endereco.numero, endereco.bairro, endereco.cidade, endereco.uf]
      .filter(Boolean).join(', ');
  }

  async function requisicao(caminho, opcoes = {}) {
    return cliente.requisitar(caminho, { metodo: opcoes.method || 'GET',
      dados: opcoes.body ? JSON.parse(opcoes.body) : undefined });
  }

  function salvar(form, operacao, sucesso) {
    ++carga; // Uma leitura iniciada antes do envio não deve substituir o formulário em andamento.
    return core.salvar({ form, operacao, atualizar: carregarDados, mensagem: avisar, sucesso });
  }

  function avisar(mensagem, erro = false) {
    const area = document.getElementById('api-message');
    if (!area) return;
    area.textContent = mensagem;
    area.hidden = !mensagem;
    area.setAttribute('aria-live', erro ? 'assertive' : 'polite');
    area.classList.toggle('error', erro);
  }

  function atualizarNavegacao() {
    const pedido = window.location.hash.slice(1);
    const ativa = Array.from(screens).find(tela => tela.id === pedido)
      || document.getElementById('pacientes');
    screens.forEach(tela => { tela.hidden = tela !== ativa; });
    links.forEach(link => {
      if (link.hash === `#${ativa.id}`) link.setAttribute('aria-current', 'page');
      else link.removeAttribute('aria-current');
    });
    document.title = `${ativa.querySelector('h1').textContent} · MedCare`;
  }

  function moldura(id, titulo, descricao, acao) {
    const secao = document.getElementById(id);
    secao.innerHTML = `
      <div class="page-heading"><div><p class="eyebrow">CUIDADO EM CADA ETAPA</p>
        <h1 id="${id}-title">${titulo}</h1><p class="page-description">${descricao}</p></div>
        ${acao || ''}</div>
      <p id="${id}-message" class="info" role="status" hidden></p>
      <div id="${id}-content"></div>`;
    return secao.querySelector(`#${id}-content`);
  }

  function mostrarErro(id, mensagem) {
    const aviso = document.getElementById(`${id}-message`);
    aviso.textContent = mensagem;
    aviso.hidden = false;
    aviso.classList.add('error');
  }

  function renderizarPacientes() {
    const content = moldura('pacientes', 'Pacientes', 'Cadastre e acompanhe as pessoas sob seus cuidados.',
      '<button type="button" data-abrir="paciente-form">+ Novo paciente</button>');
    content.innerHTML = `
      <div class="panel"><div class="toolbar"><div class="search"><label for="pacientes-search">Buscar em pacientes</label>
        <input id="pacientes-search" type="search" placeholder="Nome, CPF ou e-mail"></div>
        <span id="pacientes-count" class="count"></span></div>
        <div class="table-scroll"><table><thead><tr><th>Paciente</th><th>CPF</th><th>Nascimento</th><th>Telefone</th><th>Endereço</th></tr></thead>
        <tbody id="pacientes-rows"></tbody></table></div></div>
      <details id="paciente-form" class="form-preview panel"><summary>Adicionar paciente</summary><div class="form-preview-body">
        <form id="form-paciente"><div class="form-grid">
          <div class="field"><label for="p-nome">Nome completo</label><input id="p-nome" name="nome" required></div>
          <div class="field"><label for="p-cpf">CPF</label><input id="p-cpf" name="cpf" required></div>
          <div class="field"><label for="p-nascimento">Nascimento</label><input id="p-nascimento" name="dataNascimento" type="date" required></div>
          <div class="field"><label for="p-telefone">Telefone</label><input id="p-telefone" name="telefone" required></div>
          <div class="field"><label for="p-email">E-mail</label><input id="p-email" name="email" type="email" required></div>
          <div class="field"><label for="p-logradouro">Logradouro</label><input id="p-logradouro" name="logradouro" required></div>
          <div class="field"><label for="p-numero">Número</label><input id="p-numero" name="numero" required></div>
          <div class="field"><label for="p-complemento">Complemento</label><input id="p-complemento" name="complemento"></div>
          <div class="field"><label for="p-bairro">Bairro</label><input id="p-bairro" name="bairro" required></div>
          <div class="field"><label for="p-cidade">Cidade</label><input id="p-cidade" name="cidade" required></div>
          <div class="field"><label for="p-uf">UF</label><input id="p-uf" name="uf" maxlength="2" required></div>
          <div class="field"><label for="p-cep">CEP</label><input id="p-cep" name="cep" required></div>
        </div><div class="form-actions"><button type="submit">Salvar paciente</button></div></form></div></details>`;
    const rows = content.querySelector('#pacientes-rows');
    const filtro = content.querySelector('#pacientes-search');
    function preencher() {
      const termo = filtro.value.trim().toLocaleLowerCase('pt-BR');
      const itens = state.pacientes.filter(p => `${p.nome} ${p.cpf} ${p.email}`.toLocaleLowerCase('pt-BR').includes(termo));
      content.querySelector('#pacientes-count').textContent = `${itens.length} registro(s)`;
      rows.innerHTML = itens.length ? itens.map(p => `<tr><td>${escapeHtml(p.nome)}<span class="subtext">${escapeHtml(p.email)}</span></td>
        <td>${escapeHtml(p.cpf)}</td><td>${dataPt(p.dataNascimento)}</td><td>${escapeHtml(p.telefone)}</td>
        <td>${escapeHtml(enderecoLinha(p.endereco))}</td></tr>`).join('')
        : '<tr><td class="empty" colspan="5">Nenhum paciente cadastrado.</td></tr>';
    }
    filtro.addEventListener('input', preencher);
    preencher();
    content.querySelector('#form-paciente').addEventListener('submit', async event => {
      event.preventDefault();
      const form = event.currentTarget;
      const dados = Object.fromEntries(new FormData(form));
      const paciente = { nome: dados.nome, cpf: dados.cpf, dataNascimento: dados.dataNascimento,
        telefone: dados.telefone, email: dados.email,
        endereco: { logradouro: dados.logradouro, numero: dados.numero, complemento: dados.complemento,
          bairro: dados.bairro, cidade: dados.cidade, uf: dados.uf, cep: dados.cep } };
      await salvar(form, () => requisicao('/pacientes', { method: 'POST', body: JSON.stringify(paciente) }), 'Paciente cadastrado.');
    });
  }

  function renderizarInternacoes() {
    const content = moldura('internacoes', 'Internações', 'Acompanhe entradas, permanências e altas dos pacientes.',
      '<button type="button" data-abrir="internacao-form">+ Nova internação</button>');
    content.innerHTML = `
      <div class="panel"><div class="toolbar"><div class="search"><label for="internacoes-search">Buscar em internações</label>
        <input id="internacoes-search" type="search" placeholder="Paciente, quarto ou situação"></div>
        <span id="internacoes-count" class="count"></span></div>
        <div class="table-scroll"><table><thead><tr><th>Paciente</th><th>Profissional</th><th>Quarto</th><th>Entrada</th><th>Previsão de alta</th><th>Alta</th><th>Situação</th><th>Ações</th></tr></thead>
        <tbody id="internacoes-rows"></tbody></table></div></div>
      <details id="internacao-form" class="form-preview panel"><summary>Registrar internação</summary><div class="form-preview-body">
        <form id="form-internacao"><div class="form-grid">
          <div class="field"><label for="i-paciente">Paciente</label><select id="i-paciente" name="pacienteId" required></select></div>
          <div class="field"><label for="i-medico">Profissional responsável</label><select id="i-medico" name="medicoResponsavelId" required></select></div>
          <div class="field"><label for="i-quarto">Quarto disponível</label><select id="i-quarto" name="quartoId" required></select></div>
          <div class="field"><label for="i-entrada">Data de entrada</label><input id="i-entrada" name="dataEntrada" type="date" required></div>
          <div class="field"><label for="i-previsao">Previsão de alta</label><input id="i-previsao" name="dataPrevistaAlta" type="date"></div>
          <div class="field full"><label for="i-observacoes">Observações</label><textarea id="i-observacoes" name="observacoes"></textarea></div>
        </div><div class="form-actions"><button type="submit">Registrar entrada</button></div></form></div></details>`;
    const selectPaciente = content.querySelector('#i-paciente');
    selectPaciente.innerHTML = '<option value="">Selecione</option>' + state.pacientes.map(p =>
      `<option value="${escapeHtml(p.id)}">${escapeHtml(p.nome)} · ${escapeHtml(p.cpf)}</option>`).join('');
    const selectMedico = content.querySelector('#i-medico');
    selectMedico.innerHTML = '<option value="">Selecione</option>' + state.profissionais.map(p =>
      `<option value="${escapeHtml(p.id)}">${escapeHtml(p.nome)} · ${escapeHtml(p.registroProfissional || '')}</option>`).join('');
    const selectQuarto = content.querySelector('#i-quarto');
    const disponiveis = state.quartos.filter(q => q.vagasDisponiveis > 0);
    selectQuarto.innerHTML = '<option value="">Selecione</option>' + disponiveis.map(q =>
      `<option value="${escapeHtml(q.id)}">Quarto ${escapeHtml(q.numero)} · ${escapeHtml(q.vagasDisponiveis)} vaga(s)</option>`).join('');
    const filtro = content.querySelector('#internacoes-search');
    function preencher() {
      const termo = filtro.value.trim().toLocaleLowerCase('pt-BR');
      const itens = state.internacoes.filter(i => {
        const p = state.pacientes.find(item => item.id === i.pacienteId);
        const q = state.quartos.find(item => item.id === i.quartoId);
        return `${p?.nome || ''} ${q?.numero || ''} ${i.situacao}`.toLocaleLowerCase('pt-BR').includes(termo);
      });
      content.querySelector('#internacoes-count').textContent = `${itens.length} registro(s)`;
      content.querySelector('#internacoes-rows').innerHTML = itens.length ? itens.map(i => {
        const paciente = state.pacientes.find(p => p.id === i.pacienteId);
        const quarto = state.quartos.find(q => q.id === i.quartoId);
        const profissional = state.profissionais.find(p => p.id === i.medicoResponsavelId);
        const ativa = i.situacao === 'ATIVA';
        return `<tr><td>${escapeHtml(paciente?.nome || 'Paciente')}</td><td>${escapeHtml(profissional?.nome || i.medicoResponsavelId)}</td>
          <td>${escapeHtml(quarto?.numero || i.quartoId)}</td><td>${dataPt(i.dataEntrada)}</td><td>${dataPt(i.dataPrevistaAlta)}</td>
          <td>${dataPt(i.dataEfetivaAlta)}</td><td><span class="pill ${ativa ? '' : 'neutral'}">${ativa ? 'Em internação' : 'Alta registrada'}</span></td>
          <td>${ativa ? `<button type="button" class="row-action" data-alta="${escapeHtml(i.id)}">Registrar alta</button>` : '—'}</td></tr>`;
      }).join('') : '<tr><td class="empty" colspan="8">Nenhuma internação cadastrada.</td></tr>';
    }
    filtro.addEventListener('input', preencher);
    preencher();
    content.querySelector('#internacoes-rows').addEventListener('click', async event => {
      const botao = event.target.closest('[data-alta]');
      if (!botao) return;
      await salvar(botao.parentElement, () => requisicao(`/internacoes/${encodeURIComponent(botao.dataset.alta)}/situacao`, {
        method: 'PATCH', body: JSON.stringify({ situacao: 'ALTA', dataEfetivaAlta: core.dataLocal() })
      }), 'Alta registrada e vaga liberada.');
    });
    content.querySelector('#form-internacao').addEventListener('submit', async event => {
      event.preventDefault();
      const form = event.currentTarget;
      const dados = Object.fromEntries(new FormData(form));
      await salvar(form, () => requisicao('/internacoes', { method: 'POST', body: JSON.stringify({
        pacienteId: dados.pacienteId, medicoResponsavelId: dados.medicoResponsavelId,
        quartoId: dados.quartoId, dataEntrada: dados.dataEntrada,
        dataPrevistaAlta: dados.dataPrevistaAlta || null, observacoes: dados.observacoes || null
      }) }), 'Internação registrada.');
    });
  }

  function renderizarQuartos() {
    const content = moldura('quartos', 'Quartos', 'Consulte a disponibilidade e a ocupação dos quartos.',
      '<button type="button" data-abrir="quarto-form">+ Novo quarto</button>');
    content.innerHTML = `
      <div class="metrics" aria-label="Indicadores de quartos">
        <article class="panel"><span>Total de quartos</span><strong id="metric-total">0</strong></article>
        <article class="panel"><span>Com vagas</span><strong id="metric-disponiveis">0</strong></article>
        <article class="panel"><span>Lotados</span><strong id="metric-ocupados">0</strong></article>
        <article class="panel"><span>Vagas disponíveis</span><strong id="metric-vagas">0</strong></article>
      </div>
      <div class="panel"><div class="toolbar"><div class="search"><label for="quartos-search">Buscar quartos</label>
        <input id="quartos-search" type="search" placeholder="Número ou tipo"></div>
        <div class="field"><label for="quartos-filtro">Exibir</label><select id="quartos-filtro"><option value="todos">Todos</option><option value="disponiveis">Com vagas</option><option value="ocupados">Lotados</option></select></div>
        <span id="quartos-count" class="count"></span></div>
        <div class="table-scroll"><table><thead><tr><th>Quarto</th><th>Andar</th><th>Tipo</th><th>Ocupação</th><th>Vagas</th><th>Situação</th></tr></thead>
        <tbody id="quartos-rows"></tbody></table></div></div>
      <details id="quarto-form" class="form-preview panel"><summary>Cadastrar quarto</summary><div class="form-preview-body">
        <form id="form-quarto"><div class="form-grid">
          <div class="field"><label for="q-numero">Número do quarto</label><input id="q-numero" name="numero" required></div>
          <div class="field"><label for="q-andar">Andar</label><input id="q-andar" name="andar" type="number" required></div>
          <div class="field"><label for="q-tipo">Tipo</label><select id="q-tipo" name="tipo" required><option value="ENFERMARIA">Enfermaria</option><option value="APARTAMENTO">Apartamento</option><option value="UTI">UTI</option></select></div>
          <div class="field"><label for="q-capacidade">Capacidade máxima</label><input id="q-capacidade" name="capacidadeMaxima" type="number" min="1" value="1" required></div>
        </div><div class="form-actions"><button type="submit">Salvar quarto</button></div></form></div></details>`;
    let quartosFiltrados = state.quartos.filter(q => state.filtroQuartos === 'todos'
      || (state.filtroQuartos === 'disponiveis' ? q.vagasDisponiveis > 0 : q.vagasDisponiveis === 0));
    const filtroTipo = content.querySelector('#quartos-filtro');
    const filtroTexto = content.querySelector('#quartos-search');
    filtroTipo.value = state.filtroQuartos;
    filtroTipo.addEventListener('change', async () => {
      state.filtroQuartos = filtroTipo.value;
      try {
        if (state.filtroQuartos === 'todos') quartosFiltrados = await requisicao('/quartos');
        else quartosFiltrados = await requisicao(`/quartos/${state.filtroQuartos}`);
        preencher();
      } catch (erro) { mostrarErro('quartos', erro.message); }
    });
    function preencher() {
      const termo = filtroTexto.value.trim().toLocaleLowerCase('pt-BR');
      const itens = quartosFiltrados.filter(q => ` ${q.numero} ${q.tipo}`.toLocaleLowerCase('pt-BR').includes(termo));
      content.querySelector('#quartos-count').textContent = `${itens.length} registro(s)`;
      content.querySelector('#quartos-rows').innerHTML = itens.length ? itens.map(q => {
        const livre = q.vagasDisponiveis > 0;
        return `<tr><td>Quarto ${escapeHtml(q.numero)}</td><td>${escapeHtml(q.andar)}</td><td>${escapeHtml(q.tipo)}</td>
          <td>${escapeHtml(q.ocupacaoAtual)} / ${escapeHtml(q.capacidadeMaxima)}</td><td>${escapeHtml(q.vagasDisponiveis)}</td>
          <td><span class="pill ${livre ? '' : 'neutral'}">${livre ? 'Disponível' : 'Ocupado'}</span></td></tr>`;
      }).join('') : '<tr><td class="empty" colspan="6">Nenhum quarto encontrado.</td></tr>';
    }
    filtroTexto.addEventListener('input', preencher);
    preencher();
    const tipoQuarto = content.querySelector('#q-tipo');
    const capacidadeQuarto = content.querySelector('#q-capacidade');
    tipoQuarto.addEventListener('change', () => {
      const individual = tipoQuarto.value !== 'ENFERMARIA';
      capacidadeQuarto.disabled = individual;
      if (individual) capacidadeQuarto.value = '1';
      else capacidadeQuarto.value = '2';
    });
    if (state.indicadores) {
      const indicadores = state.indicadores;
      content.querySelector('#metric-total').textContent = indicadores.total;
      content.querySelector('#metric-disponiveis').textContent = indicadores.disponiveis;
      content.querySelector('#metric-ocupados').textContent = indicadores.ocupados;
      content.querySelector('#metric-vagas').textContent = indicadores.vagasDisponiveis;
    } else {
      ['total', 'disponiveis', 'ocupados', 'vagas'].forEach(id => { content.querySelector(`#metric-${id}`).textContent = '—'; });
    }
    content.querySelector('#form-quarto').addEventListener('submit', async event => {
      event.preventDefault();
      const form = event.currentTarget;
      const dados = Object.fromEntries(new FormData(form));
      await salvar(form, () => requisicao('/quartos', { method: 'POST', body: JSON.stringify(core.quarto(dados)) }), 'Quarto cadastrado.');
    });
  }

  function renderizarHistorico() {
    const content = moldura('historico', 'Histórico', 'Veja as internações e as consultas registradas para cada paciente.');
    content.innerHTML = `<div class="panel"><div class="toolbar"><div class="search history-select"><label for="history-patient">Selecione um paciente</label>
      <select id="history-patient"></select></div></div><div id="history-body" class="history-body"></div></div>`;
    const select = content.querySelector('#history-patient');
    select.innerHTML = '<option value="">Selecione</option>' + state.pacientes.map(p =>
      `<option value="${escapeHtml(p.id)}">${escapeHtml(p.nome)} · ${escapeHtml(p.cpf)}</option>`).join('');
    function preencher() {
      const paciente = state.pacientes.find(p => p.id === select.value);
      const body = content.querySelector('#history-body');
      if (!paciente) { body.innerHTML = '<p class="info">Selecione um paciente para ver seu histórico.</p>'; return; }
      const internacoes = state.internacoes.filter(i => i.pacienteId === paciente.id);
      const consultas = state.consultas.filter(c => c.pacienteId === paciente.id);
      const itensInternacao = internacoes.length ? internacoes.map(i => {
        const quarto = state.quartos.find(q => q.id === i.quartoId);
        return `<article class="history-item"><h3>Quarto ${escapeHtml(quarto?.numero || i.quartoId)} · ${i.situacao === 'ATIVA' ? 'Em internação' : 'Alta registrada'}</h3>
          <p><strong>Entrada:</strong> ${dataPt(i.dataEntrada)} · <strong>Previsão de alta:</strong> ${dataPt(i.dataPrevistaAlta)}</p>
          <p><strong>Alta efetiva:</strong> ${dataPt(i.dataEfetivaAlta)}</p><p><strong>Observações:</strong> ${escapeHtml(i.observacoes || '—')}</p></article>`;
      }).join('') : '<p class="info">Nenhuma internação registrada.</p>';
      const itensConsulta = consultas.length ? consultas.map(c => `<article class="history-item"><h3>${dataPt(c.data)} · ${escapeHtml(c.modalidade)}</h3>
        <p><strong>Situação:</strong> ${escapeHtml(c.situacao)}</p><p><strong>Motivo:</strong> ${escapeHtml(c.motivo || c.especialidade || '—')}</p>
        <p><strong>Observações:</strong> ${escapeHtml(c.observacoes || '—')}</p></article>`).join('')
        : '<p class="info">Nenhuma consulta registrada.</p>';
      body.innerHTML = `<h2>${escapeHtml(paciente.nome)}</h2><h3 class="history-title">Internações <span class="badge">${internacoes.length}</span></h3>
        ${itensInternacao}<h3 class="history-title">Consultas <span class="badge">${consultas.length}</span></h3>${itensConsulta}`;
    }
    select.addEventListener('change', preencher);
    preencher();
  }

  // A atualização substitui as tabelas, preservando rascunhos de outros formulários.
  function renderizarDados() {
    const secoes = ['pacientes', 'internacoes', 'quartos', 'historico'].map(id => document.getElementById(id));
    const campos = secoes.flatMap(secao => [...secao.querySelectorAll('input[id], select[id], textarea[id]')])
      .map(campo => ({ id: campo.id, valor: campo.value }));
    const detalhes = secoes.flatMap(secao => [...secao.querySelectorAll('details[id]')])
      .map(detalhe => ({ id: detalhe.id, aberto: detalhe.open }));
    renderizarPacientes(); renderizarInternacoes(); renderizarQuartos(); renderizarHistorico();
    campos.forEach(({ id, valor }) => { const campo = document.getElementById(id); if (campo) campo.value = valor; });
    detalhes.forEach(({ id, aberto }) => { document.getElementById(id).open = aberto; });
    const capacidade = document.getElementById('q-capacidade');
    capacidade.disabled = document.getElementById('q-tipo').value !== 'ENFERMARIA';
    if (capacidade.disabled) capacidade.value = '1';
    ['pacientes-search', 'internacoes-search', 'quartos-search'].forEach(id => document.getElementById(id).dispatchEvent(new Event('input')));
    document.getElementById('history-patient').dispatchEvent(new Event('change'));
  }

  let carga = 0;
  async function carregarDados() {
    const versao = ++carga;
    const dados = await Promise.all([
      requisicao('/pacientes'), requisicao('/quartos'), requisicao('/internacoes'),
      requisicao('/profissionais'), requisicao('/consultas'), requisicao('/quartos/indicadores')
    ]);
    if (versao !== carga) return;
    [state.pacientes, state.quartos, state.internacoes, state.profissionais, state.consultas, state.indicadores] = dados;
    renderizarDados();
  }

  document.addEventListener('click', event => {
    const botao = event.target.closest('[data-abrir]');
    if (botao) document.getElementById(botao.dataset.abrir).open = true;
  });
  function atualizarDados() {
    if (core.emEnvio()) return;
    avisar('Carregando dados hospitalares…');
    carregarDados().then(() => avisar('Dados hospitalares atualizados.'))
      .catch(erro => avisar(`${erro.message} Dados anteriores mantidos; navegue novamente para tentar atualizar.`, true));
  }
  window.addEventListener('hashchange', () => {
    atualizarNavegacao();
    if (['#pacientes', '#internacoes', '#quartos', '#historico'].includes(window.location.hash)) atualizarDados();
  });
  window.addEventListener('medcare:cadastros', atualizarDados);
  renderizarDados(); atualizarNavegacao(); atualizarDados();
})();
