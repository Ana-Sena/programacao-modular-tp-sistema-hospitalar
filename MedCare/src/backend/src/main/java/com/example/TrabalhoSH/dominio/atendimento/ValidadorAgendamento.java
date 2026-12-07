package com.example.TrabalhoSH.dominio.atendimento;

import java.time.LocalDateTime;
import java.util.Objects;

/** Regra sem armazenamento, reutilizável pelas consultas e pela futura agenda cirúrgica. */
public final class ValidadorAgendamento {
    private ValidadorAgendamento() { }

    public static void validarIntervalo(LocalDateTime inicio, LocalDateTime fim) {
        if (inicio == null || fim == null || !fim.isAfter(inicio)) {
            throw new IllegalArgumentException("O fim do atendimento é obrigatório e deve ser posterior ao início.");
        }
    }

    /** O chamador exclui o próprio registro e as situações que não ocupam a agenda. */
    public static void validarConflito(LocalDateTime inicio, LocalDateTime fim,
            String pacienteId, String profissionalId, LocalDateTime outroInicio,
            LocalDateTime outroFim, String outroPacienteId, String outroProfissionalId) {
        validarIntervalo(inicio, fim);
        validarIntervalo(outroInicio, outroFim);
        // [início, fim): igualdade nas extremidades permite atendimentos consecutivos.
        if (inicio.isBefore(outroFim) && outroInicio.isBefore(fim)) {
            if (Objects.equals(profissionalId, outroProfissionalId)) {
                throw new AtendimentoIndisponivelException("Profissional já possui atendimento neste intervalo.");
            }
            if (Objects.equals(pacienteId, outroPacienteId)) {
                throw new AtendimentoIndisponivelException("Paciente já possui atendimento neste intervalo.");
            }
        }
    }
}
