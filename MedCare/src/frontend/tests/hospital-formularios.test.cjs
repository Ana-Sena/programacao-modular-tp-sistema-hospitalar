const { test } = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const core = require('../assents/js/hospital-api.js');
const esperar = () => new Promise(resolve => setImmediate(resolve));

// DOM mínimo para os handlers legados; não substitui a verificação visual no navegador.
function montar(transporte) {
  const nos = new Map();
  class No {
    constructor(id) { this.id = id; this.value = ''; this.values = {}; this.disabled = false; this.resets = 0; this.listeners = {}; this.dataset = {}; this.classList = { toggle() {}, add() {} }; }
    set innerHTML(html) {
      this.html = html;
      for (const match of html.matchAll(/<(?:input|select|textarea|form|details|tbody|div|span|strong|p)[^>]*\bid="([^"]+)"[^>]*>/g)) {
        const item = new No(match[1]);
        item.value = match[0].match(/\bvalue="([^"]*)"/)?.[1] || '';
        if (item.id === 'q-tipo') item.value = 'ENFERMARIA';
        nos.set(item.id, item);
      }
    }
    querySelector(seletor) { return seletor === 'h1' ? { textContent: this.id } : obter(seletor.slice(1)); }
    querySelectorAll() { return []; }
    addEventListener(tipo, fn) { this.listeners[tipo] = fn; }
    setAttribute() {} removeAttribute() {}
    dispatchEvent(event) { this.listeners[event.type]?.(event); }
    reset() { this.resets++; this.values = {}; }
  }
  const obter = id => { if (!nos.has(id)) nos.set(id, new No(id)); return nos.get(id); };
  const screens = ['pacientes', 'internacoes', 'quartos', 'historico'].map(obter);
  const window = { MEDCARE_API_URL: '/api', location: { hash: '#internacoes' }, addEventListener() {} };
  vm.runInNewContext(fs.readFileSync(require.resolve('../assents/js/app.js'), 'utf8'), {
    window, document: { getElementById: obter, querySelectorAll: seletor => seletor === '.screen' ? screens : [], addEventListener() {} },
    MedCareHospital: { ...core, criarApi: () => ({ requisitar: transporte }) }, Event: class { constructor(type) { this.type = type; } },
    FormData: class { constructor(form) { return Object.entries(form.values); } }
  });
  return { obter };
}

test('internação e alta recarregam listas, vagas e indicadores; currentTarget pode ser limpo', async () => {
  let ocupada = false;
  const chamadas = [];
  const { obter } = montar(async (caminho, opcoes) => {
    chamadas.push({ caminho, ...opcoes });
    if (opcoes.metodo === 'POST') { ocupada = true; return {}; }
    if (opcoes.metodo === 'PATCH') { ocupada = false; return {}; }
    return { '/pacientes': [{ id: 'p1', nome: 'Ana', cpf: '123', endereco: {} }], '/profissionais': [{ id: 'm1', nome: 'Maria' }],
      '/quartos': [{ id: 'q1', numero: '101', andar: 0, tipo: 'UTI', ocupacaoAtual: ocupada ? 1 : 0, capacidadeMaxima: 1, vagasDisponiveis: ocupada ? 0 : 1 }],
      '/internacoes': ocupada ? [{ id: 'i1', pacienteId: 'p1', medicoResponsavelId: 'm1', quartoId: 'q1', situacao: 'ATIVA', dataEntrada: '2026-12-10' }] : [],
      '/consultas': [], '/quartos/indicadores': { total: 1, disponiveis: ocupada ? 0 : 1, ocupados: ocupada ? 1 : 0, vagasDisponiveis: ocupada ? 0 : 1 } }[caminho];
  });
  await esperar();
  const form = obter('form-internacao'); form.values = { pacienteId: 'p1', medicoResponsavelId: 'm1', quartoId: 'q1', dataEntrada: '2026-12-10' };
  const evento = { currentTarget: form, preventDefault() {} };
  const envio = form.listeners.submit(evento); evento.currentTarget = null; await envio;
  assert.equal(form.resets, 1);
  assert.match(obter('api-message').textContent, /Internação registrada/);
  assert.equal(obter('metric-vagas').textContent, 0);
  assert(!obter('i-quarto').html.includes('value="q1"'));
  const celula = { querySelectorAll: () => [], setAttribute() {} };
  const botao = { dataset: { alta: 'i1' }, parentElement: celula };
  await obter('internacoes-rows').listeners.click({ target: { closest: () => botao } });
  assert.equal(obter('metric-vagas').textContent, 1);
  assert(obter('i-quarto').html.includes('value="q1"'));
  const alta = chamadas.find(c => c.metodo === 'PATCH');
  assert.equal(alta.caminho, '/internacoes/i1/situacao');
  assert.deepEqual(JSON.parse(JSON.stringify(alta.dados)), { situacao: 'ALTA', dataEfetivaAlta: core.dataLocal() });
  for (const caminho of ['/internacoes', '/quartos', '/quartos/indicadores']) {
    assert.equal(chamadas.filter(c => c.caminho === caminho && c.metodo === 'GET').length, 3);
  }
});

test('falha de cadastro mantém formulário preenchido e não recarrega listas', async () => {
  let gets = 0;
  const { obter } = montar(async (_, opcoes) => {
    if (opcoes.metodo === 'POST') throw Error('Paciente já internado.');
    gets++; return [];
  });
  await esperar();
  const form = obter('form-internacao'); form.values = { pacienteId: 'p1', quartoId: 'q1', observacoes: 'Manter texto' };
  const antes = gets;
  await form.listeners.submit({ currentTarget: form, preventDefault() {} });
  assert.equal(form.resets, 0); assert.equal(form.values.observacoes, 'Manter texto'); assert.equal(gets, antes);
  assert.equal(obter('api-message').textContent, 'Paciente já internado.');
});
