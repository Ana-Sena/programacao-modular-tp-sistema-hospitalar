const { test } = require('node:test');
const assert = require('node:assert/strict');
const { criarApi, cadastro, transicoes } = require('../assents/js/consulta-api.js');
const campos = { modalidade: 'ROTINA', data: '2026-12-07', horario: '10:00', dataHoraFim: '2026-12-07T11:00', pacienteId: 'p1', medicoResponsavelId: 'm1', motivo: 'Retorno', observacoes: '' };

test('payload das três modalidades e fim obrigatório sem duração implícita', () => {
  assert.deepEqual(cadastro(campos), { ...campos, horario: '10:00:00', observacoes: null, especialidade: null, prioridade: null });
  assert.equal(cadastro({ ...campos, modalidade: 'ESPECIALIZADA', especialidade: 'Cardiologia' }).especialidade, 'Cardiologia');
  const emergencia = cadastro({ ...campos, modalidade: 'EMERGENCIA', prioridade: 'ALTA', dataHoraFim: '' });
  assert.equal(emergencia.dataHoraFim, null);
  assert.equal(emergencia.motivo, null);
  assert.equal(emergencia.prioridade, 'ALTA');
  for (const fim of ['', '2026-12-07T10:00', '2026-12-07T09:00']) {
    assert.throws(() => cadastro({ ...campos, dataHoraFim: fim }), /posterior/);
  }
});

test('URLs, filtros combinados, POST, PATCH e indicadores seguem contratos', async () => {
  const chamadas = [];
  const api = criarApi('/api', async (url, opcoes) => {
    chamadas.push({ url, ...opcoes });
    return { ok: true, json: async () => [] };
  });
  await api.listar({ pacienteId: 'p&1', medicoResponsavelId: 'm1', situacao: 'CONCLUIDA' }, true);
  assert.equal(chamadas[0].url, '/api/consultas/emergencias?pacienteId=p%261&medicoResponsavelId=m1&situacao=CONCLUIDA');
  await api.listar({}, false);
  assert.equal(chamadas[1].url, '/api/consultas');
  await api.cadastrar(cadastro(campos));
  assert.equal(chamadas[2].method, 'POST');
  assert.deepEqual(JSON.parse(chamadas[2].body), cadastro(campos));
  await api.alterar('a/b', 'CONFIRMADA');
  assert.equal(chamadas[3].url, '/api/consultas/a%2Fb/situacao');
  assert.equal(chamadas[3].method, 'PATCH');
  assert.deepEqual(JSON.parse(chamadas[3].body), { situacao: 'CONFIRMADA' });
  await api.realizadas({ dataInicial: '2026-12-01', dataFinal: '2026-12-31' });
  assert.equal(chamadas[4].url, '/api/consultas/indicadores/realizadas?dataInicial=2026-12-01&dataFinal=2026-12-31');
  await api.modalidades('');
  assert.equal(chamadas[5].url, '/api/consultas/indicadores/por-modalidade');
  await api.pacientes(); await api.profissionais();
  assert.equal(chamadas[6].url, '/api/pacientes');
  assert.equal(chamadas[7].url, '/api/profissionais');
});

test('preserva mensagens de conflito e transição; traduz falhas de rede e resposta', async () => {
  for (const mensagem of ['Profissional já possui atendimento neste intervalo.', 'Transição inválida.', 'Integração indisponível.']) {
    const api = criarApi('/api', async () => ({ ok: false, status: 409, json: async () => ({ mensagem }) }));
    await assert.rejects(api.cadastrar(campos), { message: mensagem });
  }
  await assert.rejects(criarApi('/api', async () => { throw Error('offline'); }).listar({}), /Não foi possível/);
  await assert.rejects(criarApi('/api', async () => ({ status: 502, json: async () => { throw Error(); } })).listar({}), /Resposta inválida/);
});

test('ações seguem as situações finais e o início direto de emergência', () => {
  assert.deepEqual(transicoes({ modalidade: 'ROTINA', situacao: 'AGENDADA' }), ['CONFIRMADA', 'CANCELADA', 'NAO_COMPARECEU']);
  assert.deepEqual(transicoes({ modalidade: 'ESPECIALIZADA', situacao: 'CONFIRMADA' }), ['EM_ATENDIMENTO', 'CANCELADA', 'NAO_COMPARECEU']);
  assert.deepEqual(transicoes({ modalidade: 'EMERGENCIA', situacao: 'AGUARDANDO_AVALIACAO' }), ['EM_ATENDIMENTO']);
  for (const situacao of ['CONCLUIDA', 'CANCELADA', 'NAO_COMPARECEU']) assert.deepEqual(transicoes({ modalidade: 'ROTINA', situacao }), []);
});
