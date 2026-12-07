package com.example.TrabalhoSH.dominio.atendimento;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** Consulta direcionada a uma especialidade, com observações opcionais. */
public class ConsultaEspecializada extends Consulta {

    private final String especialidade;
    private final String observacoes;

    public ConsultaEspecializada(LocalDate data, LocalTime horario, String pacienteId,
                            String medicoResponsavelId, String especialidade, String observacoes, LocalDateTime dataHoraFim) {
        this(data, horario, pacienteId, medicoResponsavelId, especialidade, observacoes, dataHoraFim, SituacaoConsulta.AGENDADA);
    }

    private ConsultaEspecializada(LocalDate data, LocalTime horario, String pacienteId,
            String medicoResponsavelId, String especialidade, String observacoes,
            LocalDateTime dataHoraFim, SituacaoConsulta situacao) {
        super(data, horario, pacienteId, medicoResponsavelId, dataHoraFim, situacao);
        this.especialidade = especialidade;
        this.observacoes = observacoes;
    }

    /** Apenas reconstitui dados salvos; não revalida a especialidade atual do profissional. */
    public static ConsultaEspecializada reconstituir(LocalDate data, LocalTime horario, String pacienteId,
            String medicoResponsavelId, String especialidade, String observacoes,
            LocalDateTime dataHoraFim, SituacaoConsulta situacao) {
        var consulta = new ConsultaEspecializada(data, horario, pacienteId, medicoResponsavelId,
                especialidade, observacoes, dataHoraFim, situacao);
        consulta.validarEstrutura();
        ValidadorAgendamento.validarIntervalo(consulta.getDataHoraInicio(), dataHoraFim);
        return consulta;
    }

    public String getEspecialidade() {
        return especialidade;
    }

    public String getObservacoes() {
        return observacoes;
    }

    @Override
    public void validarCondicoes(String especialidadeProfissional) {
        validarEstrutura();
        ValidadorAgendamento.validarIntervalo(getDataHoraInicio(), getDataHoraFim());
        exigirTexto(especialidadeProfissional, "Especialidade do médico responsável");
        // Compara o dado recebido do profissional, sem duplicá-lo como atributo.
        if (!especialidade.strip().equalsIgnoreCase(especialidadeProfissional.strip())) {
            throw new IllegalArgumentException(
                    "Especialidade da consulta incompatível com a do médico responsável.");
        }
    }

    @Override
    protected void validarDadosEspecificos() {
        exigirTexto(especialidade, "Especialidade");
    }
}
