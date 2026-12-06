// DOM mínimo para verificar estados do módulo sem navegador, servidor ou dependências.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const core = require('../assents/js/consulta-api.js');
class No {
  constructor() { this.value = ''; this.disabled = false; this.childNodes = []; this.dataset = {}; this.listeners = {}; this.textContent = ''; this.classList = { toggle() {} }; }
  addEventListener(tipo, funcao) { this.listeners[tipo] = funcao; }
  append(...nos) { this.childNodes.push(...nos.flatMap(no => no.fragmento ? no.childNodes : [no])); }
  replaceChildren(...nos) { this.childNodes = []; this.append(...nos); }
  setAttribute() {}
  querySelectorAll() { return []; }
  reset() {}
  focus() {}
}
const esperar = () => new Promise(resolve => setImmediate(resolve));
test('rejeição mantém dados, mensagens são texto, duplicação é bloqueada e sucesso atualiza', async () => {
  const nos = new Map();
  const obter = id => { if (!nos.has(id)) nos.set(id, new No()); return nos.get(id); };
  const registro = { id: 'c1', modalidade: 'ROTINA', pacienteId: 'p1', medicoResponsavelId: 'm1', data: '2026-12-07', horario: '10:00', situacao: 'AGENDADA', motivo: '<img src=x>' };
  let rejeitarPatch;
  let chamadasPatch = 0;
  const api = {
    pacientes: async () => [], profissionais: async () => [], listar: async () => [registro],
    modalidades: async () => [{ modalidade: 'ROTINA', quantidade: 1 }],
    realizadas: async () => ({ quantidade: 0, dataInicial: '2026-12-01', dataFinal: '2026-12-07' }),
    alterar: () => { chamadasPatch++; return new Promise((_, rejeitar) => { rejeitarPatch = rejeitar; }); }
  };
  vm.runInNewContext(fs.readFileSync(require.resolve('../assents/js/consultas.js'), 'utf8'), {
    document: { getElementById: obter, createElement: () => new No(), createDocumentFragment: () => Object.assign(new No(), { fragmento: true }) },
    window: { location: { hash: '#consultas' }, addEventListener() {}, MEDCARE_API_URL: '/api' },
    MedCareConsultas: { ...core, criarApi: () => api }, setTimeout
  });
  await esperar();
  const linha = obter('c-linhas').childNodes[0];
  assert.equal(linha.childNodes[3].textContent, '<img src=x>');
  const botao = linha.childNodes[5].childNodes[0];
  botao.listeners.click(); botao.listeners.click();
  assert.equal(chamadasPatch, 1);
  rejeitarPatch(Error('<b>Conflito de horário</b>'));
  await esperar();
  assert.equal(obter('c-mensagem').textContent, '<b>Conflito de horário</b>');
  assert.equal(obter('c-linhas').childNodes[0], linha);
  api.alterar = async () => { registro.situacao = 'CONFIRMADA'; };
  botao.listeners.click(); await esperar();
  assert.match(obter('c-mensagem').textContent, /sucesso/);
  assert.match(obter('c-linhas').childNodes[0].childNodes[4].textContent, /Confirmada/);
  const atual = obter('c-linhas').childNodes[0];
  api.listar = async () => { throw Error('Sem conexão'); };
  obter('c-atualizar').listeners.click(); await esperar();
  assert.equal(obter('c-linhas').childNodes[0], atual);
  assert.match(obter('c-lista-status').textContent, /não foi atualizada/);
  api.listar = async () => [];
  obter('c-atualizar').listeners.click(); await esperar();
  assert.equal(obter('c-linhas').childNodes.length, 0);
  assert.equal(obter('c-lista-status').textContent, 'Nenhum atendimento encontrado.');
});
