package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import com.example.TrabalhoSH.exception.ProfissionalIncompativelException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class ValidacoesCirurgicasTest extends AgendaTesteBase {
    @ParameterizedTest
    @ValueSource(strings = {"nome", "registro", "especialidade"})
    void profissionalInvalidoNaoEGravado(String campo) {
        var entrada = profissional();
        switch (campo) {
            case "nome" -> entrada.setNome(" ");
            case "registro" -> entrada.setRegistroProfissional(null);
            case "especialidade" -> entrada.setEspecialidade(" ");
        }
        assertThrows(IllegalArgumentException.class, () -> new ProfissionalSaudeService(jdbc).cadastrar(entrada));
        assertEquals(2, new ProfissionalSaudeService(jdbc).listar().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"situacao", "inicio", "fim", "descricao", "tipo", "id"})
    void servicoTambemRejeitaCadastroQueContornaFluxo(String campo) {
        var cirurgia = cirurgia(1, p1, m1, "s1", 8, 10);
        switch (campo) {
            case "situacao" -> cirurgia.setSituacao(SituacaoProcedimento.CONCLUIDO);
            case "inicio" -> cirurgia.setDataHoraInicio(dia.atTime(8, 0));
            case "fim" -> cirurgia.setDataHoraFim(dia.atTime(10, 0));
            case "descricao" -> cirurgia.setDescricao(null);
            case "tipo" -> cirurgia.setTipo(" ");
            case "id" -> cirurgia.setId(-1);
        }
        assertThrows(IllegalArgumentException.class, () -> cirurgias().reservarSala(cirurgia));
        assertEquals(0, totalRegistros());
    }

    @Test
    void habilitacaoUsaCadastroRealMesmoComObjetoCirurgiaoForjado() {
        var entrada = profissional();
        entrada.setTipo("clinicoGeral");
        var real = new ProfissionalSaudeService(jdbc).cadastrar(entrada);
        var cirurgia = cirurgia(1, p1, m1, "s1", 8, 10);
        cirurgia.setCirurgiao(new com.example.TrabalhoSH.model.Cirurgiao(real.getId()));
        assertThrows(ProfissionalIncompativelException.class, () -> cirurgias().reservarSala(cirurgia));
        assertEquals(0, totalRegistros());
    }

    private ProfissionalSaudeRequest profissional() {
        var entrada = new ProfissionalSaudeRequest();
        entrada.setTipo("cirurgiao");
        entrada.setNome("Maria");
        entrada.setRegistroProfissional("CRM 123");
        entrada.setEspecialidade("Cardiologia");
        return entrada;
    }
}
