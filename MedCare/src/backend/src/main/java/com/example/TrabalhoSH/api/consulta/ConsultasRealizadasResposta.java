package com.example.TrabalhoSH.api.consulta;

import java.time.LocalDate;

public record ConsultasRealizadasResposta(LocalDate dataInicial, LocalDate dataFinal, long quantidade) { }
