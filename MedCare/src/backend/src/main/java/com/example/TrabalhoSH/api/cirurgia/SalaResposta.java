package com.example.TrabalhoSH.api.cirurgia;

import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;

public record SalaResposta(String id, String numero, int andar) {
    public static SalaResposta de(SalaCirurgica sala) {
        return new SalaResposta(sala.getId(), sala.getNumero(), sala.getAndar());
    }
}
