package com.example.TrabalhoSH.dominio.atendimento;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** Consulta de rotina com motivo e observações opcionais. */
public class ConsultaRotina extends Consulta {

    private final String motivo;
    private final String observacoes;

    public ConsultaRotina(LocalDate data, LocalTime horario, String pacienteId,
                            String medicoResponsavelId, String motivo, String observacoes, LocalDateTime dataHoraFim) {
        this(data, horario, pacienteId, medicoResponsavelId, motivo, observacoes, dataHoraFim, SituacaoConsulta.AGENDADA);
    }

    private ConsultaRotina(LocalDate data, LocalTime horario, String pacienteId,
            String medicoResponsavelId, String motivo, String observacoes,
            LocalDateTime dataHoraFim, SituacaoConsulta situacao) {
        super(data, horario, pacienteId, medicoResponsavelId, dataHoraFim, situacao);
        this.motivo = motivo;
        this.observacoes = observacoes;
    }

    /** Reconstrói os dados e a situação salvos, sem executar transições. */
    public static ConsultaRotina reconstituir(LocalDate data, LocalTime horario, String pacienteId,
            String medicoResponsavelId, String motivo, String observacoes,
            LocalDateTime dataHoraFim, SituacaoConsulta situacao) {
        var consulta = new ConsultaRotina(data, horario, pacienteId, medicoResponsavelId,
                motivo, observacoes, dataHoraFim, situacao);
        consulta.validarEstrutura();
        ValidadorAgendamento.validarIntervalo(consulta.getDataHoraInicio(), dataHoraFim);
        return consulta;
    }

    public String getMotivo() {
        return motivo;
    }

    public String getObservacoes() {
        return observacoes;
    }

    @Override
    public void validarCondicoes(String especialidadeProfissional) {
        validarEstrutura();
        ValidadorAgendamento.validarIntervalo(getDataHoraInicio(), getDataHoraFim());
    }

    @Override
    protected void validarDadosEspecificos() {
        exigirTexto(motivo, "Motivo");
    }
}
