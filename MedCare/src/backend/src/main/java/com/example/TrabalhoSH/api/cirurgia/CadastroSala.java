package com.example.TrabalhoSH.api.cirurgia;

import com.fasterxml.jackson.annotation.JsonAnySetter;

public record CadastroSala(String id, String numero, Integer andar) {
    @JsonAnySetter
    public void rejeitarCampo(String campo, Object valor) {
        throw new IllegalArgumentException("Campo não permitido no cadastro de sala.");
    }
}
