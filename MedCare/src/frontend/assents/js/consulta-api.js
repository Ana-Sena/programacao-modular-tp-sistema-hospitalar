(function (root) {
  'use strict';
  function criarApi(base, transporte = globalThis.fetch) {
    async function requisitar(caminho, { metodo = 'GET', dados, parametros = {} } = {}) {
      const consulta = new URLSearchParams();
      Object.entries(parametros).forEach(([chave, valor]) => {
        if (valor !== '' && valor != null) consulta.set(chave, valor);
      });
      const url = base.replace(/\/$/, '') + caminho + (consulta.size ? `?${consulta}` : '');
      let resposta;
      try {
        resposta = await transporte(url, {
          method: metodo, headers: dados ? { 'Content-Type': 'application/json' } : {},
          body: dados ? JSON.stringify(dados) : undefined,
          signal: AbortSignal.timeout(15000)
        });
      } catch {
        throw new Error('Não foi possível acessar a API. Confira a conexão, o backend e o proxy local.');
      }
      let conteudo;
      try { conteudo = await resposta.json(); } catch {
        throw new Error(`Resposta inválida da API (HTTP ${resposta.status}).`);
      }
      if (!resposta.ok) throw new Error(conteudo.mensagem || `Falha na API (HTTP ${resposta.status}).`);
      return conteudo;
    }
    return {
      requisitar,
      listar: (filtros, emergencias) => requisitar(emergencias ? '/consultas/emergencias' : '/consultas', { parametros: filtros }),
      cadastrar: dados => requisitar('/consultas', { metodo: 'POST', dados }),
      alterar: (id, situacao) => requisitar(`/consultas/${encodeURIComponent(id)}/situacao`, { metodo: 'PATCH', dados: { situacao } }),
      pacientes: () => requisitar('/pacientes'), profissionais: () => requisitar('/profissionais'),
      realizadas: parametros => requisitar('/consultas/indicadores/realizadas', { parametros }),
      modalidades: situacao => requisitar('/consultas/indicadores/por-modalidade', { parametros: { situacao } })
    };
  }
  function cadastro(campos) {
    const emergencia = campos.modalidade === 'EMERGENCIA';
    const horario = campos.horario.length === 5 ? `${campos.horario}:00` : campos.horario;
    if (!emergencia && (!campos.dataHoraFim || new Date(campos.dataHoraFim) <= new Date(`${campos.data}T${horario}`))) {
      throw new Error('O término deve ser posterior ao início da consulta.');
    }
    return {
      modalidade: campos.modalidade, data: campos.data, horario,
      pacienteId: campos.pacienteId.trim(), medicoResponsavelId: campos.medicoResponsavelId.trim(),
      motivo: campos.modalidade === 'ROTINA' ? campos.motivo : null,
      especialidade: campos.modalidade === 'ESPECIALIZADA' ? campos.especialidade : null,
      observacoes: emergencia ? null : campos.observacoes || null,
      prioridade: emergencia ? campos.prioridade : null,
      dataHoraFim: emergencia ? null : campos.dataHoraFim
    };
  }
  function transicoes(atendimento) {
    const fluxo = atendimento.modalidade === 'EMERGENCIA'
      ? { AGUARDANDO_AVALIACAO: ['EM_ATENDIMENTO'], EM_ATENDIMENTO: ['CONCLUIDA'] }
      : { AGENDADA: ['CONFIRMADA', 'CANCELADA', 'NAO_COMPARECEU'],
        CONFIRMADA: ['EM_ATENDIMENTO', 'CANCELADA', 'NAO_COMPARECEU'], EM_ATENDIMENTO: ['CONCLUIDA'] };
    return fluxo[atendimento.situacao] || [];
  }
  const funcoes = { criarApi, cadastro, transicoes };
  if (typeof module !== 'undefined') module.exports = funcoes;
  else root.MedCareConsultas = funcoes;
})(globalThis);
