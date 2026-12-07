package com.example.TrabalhoSH.api.cirurgia;

import com.example.TrabalhoSH.model.ProcedimentoCirurgico;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import java.time.LocalDateTime;

public record ProcedimentoResposta(int id, String pacienteId, String cirurgiaoId, String salaId,
        String descricao, String tipo, String observacoesPreOperatorias, String observacoesPosOperatorias,
        LocalDateTime dataHoraPrevista, LocalDateTime dataHoraFimPrevista,
        LocalDateTime dataHoraInicio, LocalDateTime dataHoraFim, SituacaoProcedimento situacao) {
    public static ProcedimentoResposta de(ProcedimentoCirurgico p) {
        return new ProcedimentoResposta(p.getId(), p.getPaciente().getId(), p.getCirurgiao().getId(),
                p.getSalaCirurgica().getId(), p.getDescricao(), p.getTipo(), p.getObservacoesPreOperatorias(),
                p.getObservacoesPosOperatorias(), p.getDataHoraPrevista(), p.getDataHoraFimPrevista(),
                p.getDataHoraInicio(), p.getDataHoraFim(), p.getSituacao());
    }
}
