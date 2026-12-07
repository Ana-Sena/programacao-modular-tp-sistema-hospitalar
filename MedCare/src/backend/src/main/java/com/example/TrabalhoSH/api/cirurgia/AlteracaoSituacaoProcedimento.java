package com.example.TrabalhoSH.api.cirurgia;

import com.fasterxml.jackson.annotation.JsonAnySetter;

public record AlteracaoSituacaoProcedimento(String situacao) {
    @JsonAnySetter
    public void rejeitarCampo(String campo, Object valor) {
        throw new IllegalArgumentException("Campo não permitido na alteração de situação.");
    }
}
