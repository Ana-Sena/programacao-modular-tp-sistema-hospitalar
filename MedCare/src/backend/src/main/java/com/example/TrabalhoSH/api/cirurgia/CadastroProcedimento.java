package com.example.TrabalhoSH.api.cirurgia;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import java.time.LocalDateTime;

/** Apenas IDs de cadastros reais; situação e datas efetivas são controladas pelo serviço. */
public record CadastroProcedimento(Integer id, String pacienteId, String cirurgiaoId, String salaId,
        String descricao, String tipo, String observacoesPreOperatorias, String observacoesPosOperatorias,
        LocalDateTime dataHoraPrevista, LocalDateTime dataHoraFimPrevista) {
    @JsonAnySetter
    public void rejeitarCampo(String campo, Object valor) {
        throw new IllegalArgumentException("Campo não permitido no cadastro de procedimento.");
    }
}
