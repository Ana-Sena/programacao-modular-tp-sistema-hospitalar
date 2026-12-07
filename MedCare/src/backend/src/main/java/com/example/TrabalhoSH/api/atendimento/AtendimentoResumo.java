package com.example.TrabalhoSH.api.atendimento;

import java.time.LocalDateTime;

/** Identidade é (modalidade, id): String nas consultas/emergências, Integer nas cirurgias. */
public record AtendimentoResumo(Object id, ModalidadeAtendimento modalidade, String pacienteId,
        String medicoResponsavelId, LocalDateTime dataHoraInicio, LocalDateTime dataHoraFim, String situacao) { }
