package com.example.TrabalhoSH.dominio.atendimento;

/** Conflito de agenda; tratado como HTTP 409 pelo ConsultaErros existente. */
public class AtendimentoIndisponivelException extends IllegalStateException {
    public AtendimentoIndisponivelException(String mensagem) {
        super(mensagem);
    }
}
