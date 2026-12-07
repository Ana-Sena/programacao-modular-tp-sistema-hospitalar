const { test } = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const core = require('../assents/js/hospital-api.js');
class No {
  constructor() { this.value = ''; this.disabled = false; this.childNodes = []; this.dataset = {}; this.listeners = {}; this.textContent = ''; this.values = {}; this.resets = 0; this.classList = { toggle() {} }; }
  addEventListener(tipo, fn) { this.listeners[tipo] = fn; }
  append(...nos) { this.childNodes.push(...nos); }
  replaceChildren(...nos) { this.childNodes = nos; }
  setAttribute() {}
  querySelectorAll() { return []; }
  reset() { this.values = {}; this.resets++; }
  set innerHTML(_) { throw Error('A tela deve renderizar dados como texto'); }
}
const esperar = () => new Promise(resolve => setImmediate(resolve));
function montar(api, hash = '#cirurgias') {
  const nos = new Map(), obter = id => { if (!nos.has(id)) nos.set(id, new No()); return nos.get(id); };
  const window = { location: { hash }, MEDCARE_API_URL: '/api', listeners: {},
    addEventListener(tipo, fn) { this.listeners[tipo] = fn; }, dispatchEvent() {} };
  vm.runInNewContext(fs.readFileSync(require.resolve('../assents/js/hospital.js'), 'utf8'), {
    document: { getElementById: obter, createElement: () => new No() }, window, Event: class {},
    MedCareHospital: { ...core, criarApi: () => api }, FormData: class { constructor(form) { return Object.entries(form.values); } }
  });
  return { obter, window };
}
function apiBase() {
  return { pacientes: async () => [{ id: 'p1', nome: '<img src=x>', cpf: 'cpf' }],
    profissionais: async () => [{ id: 'm1', nome: 'Ana', tipo: 'cirurgiao', especialidade: 'Geral', registroProfissional: 'CRM' },
      { id: 'm2', nome: 'Ana', tipo: 'especialista', especialidade: 'Cirurgia', registroProfissional: 'CRM2' }],
    salas: async () => [{ id: 's1', numero: '101', andar: 0 }], cirurgias: async () => [],
    atendimentos: async () => [], porProfissional: async () => [], porModalidade: async () => [] };
}

test('cirurgia usa seleção habilitada, preserva formulário em 409 e atualiza após salvar', async () => {
  const api = apiBase(); let rejeitar, chamadas = 0, enviado, sucesso = false;
  api.cadastrarCirurgia = dados => {
    chamadas++; enviado = dados;
    if (sucesso) { api.cirurgias = async () => [{ ...dados, situacao: 'AGENDADO' }]; return Promise.resolve(); }
    return new Promise((_, reject) => { rejeitar = reject; });
  };
  const { obter } = montar(api); await esperar();
  assert.deepEqual(obter('cir-cirurgiaoId').childNodes.map(n => n.value), ['', 'm1']);
  assert.equal(obter('cir-pacienteId').childNodes[1].textContent, '<img src=x> · cpf');
  const form = obter('cir-form'); form.values = { id: '1', pacienteId: 'p1', cirurgiaoId: 'm1', salaId: 's1',
    descricao: 'Descrição preenchida', tipo: 'Livre', dataHoraPrevista: '2026-12-10T08:00', dataHoraFimPrevista: '2026-12-10T10:00' };
  const evento = { currentTarget: form, preventDefault() {} };
  form.listeners.submit(evento); evento.currentTarget = null;
  form.listeners.submit({ currentTarget: form, preventDefault() {} });
  assert.equal(chamadas, 1); assert.equal(enviado.id, 1);
  rejeitar(Error('<b>Sala ocupada</b>')); await esperar();
  assert.equal(form.resets, 0); assert.equal(form.values.descricao, 'Descrição preenchida');
  assert.equal(obter('cirurgias-status').textContent, '<b>Sala ocupada</b>');
  sucesso = true;
  form.listeners.submit({ currentTarget: form, preventDefault() {} }); await esperar();
  assert.equal(form.resets, 1);
  const linha = obter('cir-linhas').childNodes[0];
  assert.match(linha.childNodes[0].textContent, /Descrição preenchida/);
  assert.deepEqual(linha.childNodes[5].childNodes.map(n => n.textContent), ['Consultar', 'Iniciar', 'Cancelar']);
  assert.match(obter('cirurgias-status').textContent, /sucesso/);
  api.cirurgia = async () => ({ ...enviado, situacao: 'AGENDADO' });
  linha.childNodes[5].childNodes[0].listeners.click(); await esperar();
  assert.equal(obter('cir-detalhes').open, true);
  api.alterarCirurgia = async (id, situacao) => {
    assert.equal(id, 1); assert.equal(situacao, 'EM_ANDAMENTO');
    api.cirurgias = async () => [{ ...enviado, situacao }];
    return { ...enviado, situacao, dataHoraInicio: '2026-12-10T08:01:00' };
  };
  linha.childNodes[5].childNodes[1].listeners.click(); await esperar();
  assert.match(obter('cirurgias-status').textContent, /Situação atualizada/);
  assert.deepEqual(obter('cir-linhas').childNodes[0].childNodes[5].childNodes.map(n => n.textContent), ['Consultar', 'Concluir', 'Cancelar']);

});

test('atendimentos ajusta situações, combina filtros, diferencia IDs e mostra indicadores da API', async () => {
  const api = apiBase(); let filtros;
  api.atendimentos = async entrada => { filtros = entrada; return [
    { id: '1', modalidade: 'ROTINA', pacienteId: 'p1', medicoResponsavelId: 'm1', situacao: 'AGENDADA', dataHoraInicio: '2026-12-10T08:00' },
    { id: 1, modalidade: 'CIRURGIA', pacienteId: 'p1', medicoResponsavelId: 'm1', situacao: 'AGENDADO', dataHoraInicio: '2026-12-10T10:00' } ]; };
  api.porModalidade = async () => [{ modalidade: 'CIRURGIA', quantidade: 42 }];
  api.porProfissional = async () => [{ profissionalId: 'm1', nome: '<b>Ana</b>', quantidade: 77 }];
  const { obter } = montar(api, '#atendimentos'); await esperar();
  assert.deepEqual(obter('a-linhas').childNodes.map(n => n.dataset.chave), ['ROTINA:1', 'CIRURGIA:1']);
  assert.equal(obter('a-modalidades').childNodes[0].textContent, 'Cirurgia: 42');
  assert.equal(obter('a-profissionais').childNodes[0].textContent, '<b>Ana</b> (m1): 77');
  obter('a-situacao').value = 'CONCLUIDA'; obter('a-modalidade').value = 'CIRURGIA';
  obter('a-modalidade').listeners.change(); assert.equal(obter('a-situacao').value, '');
  assert(!obter('a-situacao').childNodes.some(n => n.value === 'CONCLUIDA'));
  obter('a-filtros').values = { pacienteId: 'p1', medicoResponsavelId: 'm1', modalidade: 'CIRURGIA', situacao: 'AGENDADO' };
  obter('a-filtros').listeners.submit({ currentTarget: obter('a-filtros'), preventDefault() {} }); await esperar();
  assert.equal(filtros.pacienteId, 'p1'); assert.equal(filtros.situacao, 'AGENDADO');
  const anterior = obter('a-linhas').childNodes[0];
  api.atendimentos = async () => { throw Error('offline'); };
  obter('atendimentos-atualizar').listeners.click(); await esperar();
  assert.equal(obter('a-linhas').childNodes[0], anterior); assert.match(obter('a-lista-status').textContent, /mantida/);
});


test('profissional exige especialidade por categoria e recarrega lista após cadastro', async () => {
  const api = apiBase(); let gravado;
  api.cadastrarProfissional = async dados => { gravado = dados; api.profissionais = async () => [{ ...dados, id: 'novo' }]; };
  const { obter } = montar(api, '#profissionais'); await esperar();
  obter('pro-tipo').value = 'clinicoGeral'; obter('pro-tipo').listeners.change();
  assert.equal(obter('pro-especialidade').required, false);
  obter('pro-tipo').value = 'cirurgiao'; obter('pro-tipo').listeners.change();
  assert.equal(obter('pro-especialidade').required, true);
  const form = obter('pro-form'); form.values = { tipo: 'cirurgiao', nome: '<img>Nome', registroProfissional: 'CRM 1', especialidade: 'Geral' };
  form.listeners.submit({ currentTarget: form, preventDefault() {} }); await esperar();
  assert.equal(gravado.tipo, 'cirurgiao'); assert.equal(form.resets, 1);
  assert.equal(obter('pro-linhas').childNodes[0].childNodes[0].textContent, '<img>Nome');
  assert.equal(obter('pro-linhas').childNodes[0].childNodes[1].textContent, 'Cirurgião');
});
