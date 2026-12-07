(function (root) {
  'use strict';
  const consultas = typeof module !== 'undefined' ? require('./consulta-api.js') : root.MedCareConsultas;
  function criarApi(base, transporte) {
    const { requisitar } = consultas.criarApi(base, transporte);
    return {
      requisitar,
      profissionais: () => requisitar('/profissionais'),
      cadastrarProfissional: dados => requisitar('/profissionais', { metodo: 'POST', dados }),
      pacientes: () => requisitar('/pacientes'),
      salas: () => requisitar('/salas-cirurgicas'),
      cadastrarSala: dados => requisitar('/salas-cirurgicas', { metodo: 'POST', dados }),
      cirurgias: () => requisitar('/procedimentos-cirurgicos'),
      cirurgia: id => requisitar(`/procedimentos-cirurgicos/${encodeURIComponent(id)}`),
      cadastrarCirurgia: dados => requisitar('/procedimentos-cirurgicos', { metodo: 'POST', dados }),
      alterarCirurgia: (id, situacao) => requisitar(`/procedimentos-cirurgicos/${encodeURIComponent(id)}/situacao`, { metodo: 'PATCH', dados: { situacao } }),
      atendimentos: parametros => requisitar('/atendimentos', { parametros }),
      porProfissional: () => requisitar('/atendimentos/indicadores/por-profissional'),
      porModalidade: () => requisitar('/atendimentos/indicadores/por-modalidade')
    };
  }
  function inteiro(valor, campo, positivo = false) {
    if (valor == null || String(valor).trim() === '' || !Number.isInteger(Number(valor))
      || Number(valor) > 2147483647 || Number(valor) < (positivo ? 1 : -2147483648)) {
      throw new Error(`${campo} deve ser um inteiro${positivo ? ' positivo' : ''}.`);
    }
    return Number(valor);
  }
  function quarto(dados) {
    return { numero: dados.numero, andar: inteiro(dados.andar, 'Andar'), tipo: dados.tipo,
      capacidadeMaxima: dados.tipo === 'ENFERMARIA' ? inteiro(dados.capacidadeMaxima, 'Capacidade', true) : 1 };
  }
  function sala(dados) {
    return { id: dados.id.trim(), numero: dados.numero.trim(), andar: inteiro(dados.andar, 'Andar') };
  }
  function profissional(dados) {
    return { tipo: dados.tipo, nome: dados.nome, registroProfissional: dados.registroProfissional,
      especialidade: dados.especialidade || null, telefone: dados.telefone || null, email: dados.email || null };
  }
  function cirurgia(dados) {
    const inicio = new Date(dados.dataHoraPrevista), fim = new Date(dados.dataHoraFimPrevista);
    if (!Number.isFinite(inicio.getTime()) || !Number.isFinite(fim.getTime()) || fim <= inicio) {
      throw new Error('O término previsto deve ser posterior ao início.');
    }
    for (const campo of ['pacienteId', 'cirurgiaoId', 'salaId', 'descricao', 'tipo']) {
      if (!dados[campo]?.trim()) throw new Error('Preencha paciente, cirurgião, sala, descrição e tipo.');
    }
    return { id: inteiro(dados.id, 'Identificador do procedimento', true), pacienteId: dados.pacienteId,
      cirurgiaoId: dados.cirurgiaoId, salaId: dados.salaId, descricao: dados.descricao, tipo: dados.tipo,
      observacoesPreOperatorias: dados.observacoesPreOperatorias || null,
      observacoesPosOperatorias: dados.observacoesPosOperatorias || null,
      dataHoraPrevista: dados.dataHoraPrevista, dataHoraFimPrevista: dados.dataHoraFimPrevista };
  }
  function dataLocal(agora = new Date()) {
    return `${agora.getFullYear()}-${String(agora.getMonth() + 1).padStart(2, '0')}-${String(agora.getDate()).padStart(2, '0')}`;
  }
  const situacoesConsulta = ['AGENDADA', 'CONFIRMADA', 'EM_ATENDIMENTO', 'CONCLUIDA', 'CANCELADA', 'NAO_COMPARECEU'];
  const situacoesEmergencia = ['AGUARDANDO_AVALIACAO', 'EM_ATENDIMENTO', 'CONCLUIDA'];
  const situacoesCirurgia = ['AGENDADO', 'EM_ANDAMENTO', 'CONCLUIDO', 'CANCELADO'];
  function situacoes(modalidade) {
    if (modalidade === 'CIRURGIA') return [...situacoesCirurgia];
    if (modalidade === 'EMERGENCIA') return [...situacoesEmergencia];
    if (modalidade) return [...situacoesConsulta];
    return [...new Set([...situacoesConsulta, ...situacoesEmergencia, ...situacoesCirurgia])];
  }
  function transicoes(situacao) {
    return { AGENDADO: ['EM_ANDAMENTO', 'CANCELADO'], EM_ANDAMENTO: ['CONCLUIDO', 'CANCELADO'] }[situacao] || [];
  }
  // Compartilhado pelos formulários hospitalares; o reset só ocorre após confirmação da gravação.
  let enviando = false;
  async function salvar({ form, operacao, atualizar, mensagem, sucesso = 'Registro salvo com sucesso.' }) {
    if (enviando) { mensagem('Aguarde a operação em andamento.'); return false; }
    enviando = true;
    const controles = [...form.querySelectorAll('button, input, select, textarea')];
    const anteriores = controles.map(no => no.disabled);
    controles.forEach(no => { no.disabled = true; });
    form.setAttribute('aria-busy', 'true');
    let salvo = false;
    try {
      mensagem('Salvando…');
      await operacao();
      salvo = true;
      if (form.reset) form.reset();
      await atualizar();
      mensagem(sucesso);
      return true;
    } catch (erro) {
      mensagem(salvo ? `${sucesso} Não foi possível atualizar os dados: ${erro.message} Use Atualizar; não repita o cadastro.` : erro.message, true);
      return false;
    } finally {
      controles.forEach((no, i) => { no.disabled = anteriores[i]; });
      form.setAttribute('aria-busy', 'false');
      enviando = false;
    }
  }
  const funcoes = { criarApi, quarto, sala, profissional, cirurgia, dataLocal, situacoes, transicoes, salvar, emEnvio: () => enviando };
  if (typeof module !== 'undefined') module.exports = funcoes;
  else root.MedCareHospital = funcoes;
})(globalThis);
