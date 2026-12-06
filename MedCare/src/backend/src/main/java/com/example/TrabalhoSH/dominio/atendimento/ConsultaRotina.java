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
        super(data, horario, pacienteId, medicoResponsavelId, dataHoraFim);
        this.motivo = motivo;
        this.observacoes = observacoes;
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
