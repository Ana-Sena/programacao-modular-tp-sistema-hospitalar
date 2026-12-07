const { test } = require('node:test');
const assert = require('node:assert/strict');
const core = require('../assents/js/hospital-api.js');

test('capacidade não depende de campo desabilitado no FormData e andar zero é válido', () => {
  for (const tipo of ['UTI', 'APARTAMENTO']) {
    assert.deepEqual(core.quarto({ numero: '101', andar: '0', tipo }), { numero: '101', andar: 0, tipo, capacidadeMaxima: 1 });
    assert.equal(core.quarto({ numero: '101', andar: '-1', tipo, capacidadeMaxima: '99' }).capacidadeMaxima, 1);
  }
  assert.equal(core.quarto({ numero: '101', andar: '1', tipo: 'ENFERMARIA', capacidadeMaxima: '4' }).capacidadeMaxima, 4);
  assert.throws(() => core.quarto({ andar: '1', tipo: 'ENFERMARIA' }), /Capacidade/);
});

test('alta usa o calendário local nas viradas de dia e ano', () => {
  const anterior = process.env.TZ;
  try {
    process.env.TZ = 'America/Sao_Paulo';
    assert.equal(core.dataLocal(new Date('2027-01-01T01:30:00Z')), '2026-12-31');
    process.env.TZ = 'Pacific/Kiritimati';
    assert.equal(core.dataLocal(new Date('2026-12-31T12:30:00Z')), '2027-01-01');
  } finally { if (anterior === undefined) delete process.env.TZ; else process.env.TZ = anterior; }
});

const campos = { id: '17', pacienteId: 'uuid-p', cirurgiaoId: 'uuid-m', salaId: 's1', descricao: 'Cirurgia', tipo: 'Livre',
  dataHoraPrevista: '2026-12-10T08:00', dataHoraFimPrevista: '2026-12-10T10:00', situacao: 'CONCLUIDO', dataHoraInicio: '2026-12-10T08:00' };
test('DTOs de cirurgia, sala e profissional usam somente os campos aceitos', () => {
  const dados = core.cirurgia(campos);
  assert.equal(dados.id, 17); assert.equal(dados.situacao, undefined); assert.equal(dados.dataHoraInicio, undefined);
  assert.equal(dados.observacoesPreOperatorias, null); assert.equal(dados.dataHoraFimPrevista, campos.dataHoraFimPrevista);
  for (const id of ['0', '-1', '', '1.5', '2147483648']) assert.throws(() => core.cirurgia({ ...campos, id }), /inteiro/);
  assert.throws(() => core.cirurgia({ ...campos, dataHoraFimPrevista: campos.dataHoraPrevista }), /posterior/);
  assert.throws(() => core.cirurgia({ ...campos, pacienteId: '' }), /Preencha/);
  assert.deepEqual(core.sala({ id: 's1', numero: '101', andar: '0', situacao: 'LIVRE' }), { id: 's1', numero: '101', andar: 0 });
  assert.deepEqual(core.profissional({ tipo: 'cirurgiao', nome: 'Ana', registroProfissional: 'CRM', especialidade: 'Geral' }),
    { tipo: 'cirurgiao', nome: 'Ana', registroProfissional: 'CRM', especialidade: 'Geral', telefone: null, email: null });
});

test('rotas compartilham a base, codificam IDs e preservam erros da API', async () => {
  const chamadas = [];
  const api = core.criarApi('/api', async (url, opcoes) => { chamadas.push({ url, ...opcoes }); return { ok: true, json: async () => [] }; });
  await api.cadastrarProfissional({ nome: 'Ana' }); await api.cadastrarSala({ id: 's1' });
  await api.cadastrarCirurgia(core.cirurgia(campos)); await api.cirurgia('1/2'); await api.alterarCirurgia(17, 'EM_ANDAMENTO');
  await api.atendimentos({ pacienteId: 'p&1', medicoResponsavelId: 'm', situacao: 'AGENDADO', modalidade: 'CIRURGIA' });
  await api.porProfissional(); await api.porModalidade();
  assert.deepEqual(chamadas.map(c => c.url), ['/api/profissionais', '/api/salas-cirurgicas', '/api/procedimentos-cirurgicos',
    '/api/procedimentos-cirurgicos/1%2F2', '/api/procedimentos-cirurgicos/17/situacao',
    '/api/atendimentos?pacienteId=p%261&medicoResponsavelId=m&situacao=AGENDADO&modalidade=CIRURGIA',
    '/api/atendimentos/indicadores/por-profissional', '/api/atendimentos/indicadores/por-modalidade']);
  assert.deepEqual(JSON.parse(chamadas[4].body), { situacao: 'EM_ANDAMENTO' });
  assert.equal(chamadas[4].method, 'PATCH');
  for (const status of [400, 404, 409, 500]) {
    const falha = core.criarApi('/api', async () => ({ ok: false, status, json: async () => ({ mensagem: '<b>Conflito</b>' }) }));
    await assert.rejects(falha.cadastrarCirurgia({}), { message: '<b>Conflito</b>' });
  }
});

test('situações por modalidade e transições cirúrgicas preservam enums', () => {
  assert(core.situacoes('CIRURGIA').includes('CONCLUIDO'));
  assert(!core.situacoes('CIRURGIA').includes('CONCLUIDA'));
  assert(!core.situacoes('EMERGENCIA').includes('AGENDADA'));
  assert(core.situacoes('').includes('AGUARDANDO_AVALIACAO'));
  assert.deepEqual(core.transicoes('AGENDADO'), ['EM_ANDAMENTO', 'CANCELADO']);
  assert.deepEqual(core.transicoes('EM_ANDAMENTO'), ['CONCLUIDO', 'CANCELADO']);
  assert.deepEqual(core.transicoes('CONCLUIDO'), []); assert.deepEqual(core.transicoes('CANCELADO'), []);
});

test('salvar bloqueia duplicação, mantém formulário em erro e atualiza somente após gravação', async () => {
  const input = { disabled: false, value: 'dados preenchidos' }, mensagens = [], eventos = [];
  const form = { querySelectorAll: () => [input], setAttribute() {}, reset() { input.value = ''; eventos.push('reset'); } };
  let rejeitar, chamadas = 0;
  const opcoes = { form, operacao: () => { chamadas++; return new Promise((_, reject) => { rejeitar = reject; }); },
    atualizar: async () => eventos.push('atualizar'), mensagem: texto => mensagens.push(texto) };
  const primeira = core.salvar(opcoes); await core.salvar(opcoes);
  assert.equal(chamadas, 1); assert.equal(input.disabled, true);
  rejeitar(Error('Sala ocupada')); await primeira;
  assert.equal(input.value, 'dados preenchidos'); assert.equal(input.disabled, false); assert.deepEqual(eventos, []);
  assert.equal(mensagens.at(-1), 'Sala ocupada');
  await core.salvar({ ...opcoes, operacao: async () => eventos.push('POST') });
  assert.deepEqual(eventos, ['POST', 'reset', 'atualizar']);
  assert.match(mensagens.at(-1), /sucesso/);
  await core.salvar({ ...opcoes, operacao: async () => {}, atualizar: async () => { throw Error('offline'); } });
  assert.match(mensagens.at(-1), /não repita o cadastro/);
});
