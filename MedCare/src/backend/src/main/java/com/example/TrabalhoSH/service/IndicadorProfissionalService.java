package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.model.ProcedimentoCirurgico;

import java.util.List;

public class IndicadorProfissionalService {

    //Conta os procedimentos de determinado cirurgião
    public long contarProcedimentosPorProfissional(
            List<ProcedimentoCirurgico> procedimentos,
            Long idProfissional) {

        return procedimentos.stream()
                .filter(p -> p.getCirurgiao() != null)
                .filter(p -> p.getCirurgiao().getId().equals(idProfissional))
                .count();
    }
}
