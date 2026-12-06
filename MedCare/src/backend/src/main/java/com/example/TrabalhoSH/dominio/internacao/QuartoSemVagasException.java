package com.example.TrabalhoSH.dominio.internacao;

/** Indica que a capacidade do quarto jÃ¡ estÃ¡ totalmente ocupada. */
public class QuartoSemVagasException extends IllegalStateException {

    public QuartoSemVagasException(String mensagem) {
        super(mensagem);
    }
}
