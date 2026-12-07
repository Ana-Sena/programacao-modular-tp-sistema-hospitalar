package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.consulta.*;
import com.example.TrabalhoSH.dominio.atendimento.AtendimentoIndisponivelException;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class AgendaIntegradaTest extends AgendaTesteBase {
    @ParameterizedTest
    @CsvSource({"C,S,true", "C,S,false", "S,C,true", "S,C,false"})
    void conflitosCruzadosNosDoisSentidosPreservamRegistro(String primeiro, String segundo, boolean mesmoPaciente) {
        cadastrar(primeiro, 1, p1, m1, "s1", 8, 10);
        var erro = assertThrows(AtendimentoIndisponivelException.class, () ->
                cadastrar(segundo, 2, mesmoPaciente ? p1 : p2, mesmoPaciente ? m2 : m1, "s2", 9, 11));
        assertEquals(409, new ConsultaErros().conflito(erro).getStatusCode().value());
        assertTrue(erro.getMessage().contains(mesmoPaciente ? "Paciente" : "Profissional"));
        assertEquals(1, totalRegistros());
        if (primeiro.equals("C")) assertEquals("AGENDADA", consultas().listar().get(0).situacao());
        else assertEquals(SituacaoProcedimento.AGENDADO, cirurgias().listarProcedimentos().get(0).getSituacao());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void cirurgiasEmSalasDiferentesCompartilhandoPacienteOuCirurgiao(boolean mesmoPaciente) {
        cadastrar("S", 1, p1, m1, "s1", 8, 10);
        assertThrows(AtendimentoIndisponivelException.class, () ->
                cadastrar("S", 2, mesmoPaciente ? p1 : p2, mesmoPaciente ? m2 : m1, "s2", 9, 11));
        assertEquals(1, totalRegistros());
    }

    @Test
    void salaOcupadaMantemErro409ComRecursosHumanosDiferentes() {
        cadastrar("S", 1, p1, m1, "s1", 8, 10);
        var erro = assertThrows(ResponseStatusException.class, () -> cadastrar("S", 2, p2, m2, "s1", 9, 11));
        assertEquals(409, erro.getStatusCode().value());
        assertEquals("A sala cirúrgica já está reservada nesse horário.", erro.getReason());
        assertEquals(1, totalRegistros());
    }

    @ParameterizedTest
    @CsvSource({"C,C", "C,S", "S,C", "S,S"})
    void permiteExtremidadesConsecutivasNosDoisLimites(String primeiro, String segundo) {
        cadastrar(primeiro, 1, p1, m1, "s1", 8, 10);
        cadastrar(segundo, 2, p1, m1, "s1", 10, 12);
        cadastrar(segundo, 3, p1, m1, "s1", 6, 8);
        assertEquals(3, totalRegistros());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCELADA", "NAO_COMPARECEU"})
    void consultaLiberadaPermiteCirurgiaMasNaoPodeSerReativada(String situacao) {
        var consulta = consultas().cadastrar(consulta(p1, m1, 8, 10));
        consultas().alterarSituacao(consulta.id(), new AlteracaoSituacao(situacao));
        cadastrar("S", 1, p1, m1, "s1", 8, 10);
        assertThrows(AtendimentoIndisponivelException.class, () -> consultas().alterarSituacao(consulta.id(), new AlteracaoSituacao("CONFIRMADA")));
        assertEquals(situacao, consultas().buscar(consulta.id()).situacao());
        assertEquals(2, totalRegistros());
    }

    @Test
    void cirurgiaCanceladaLiberaConsultaESalaSemMutacaoSilenciosa() {
        var cirurgia = cirurgias().reservarSala(cirurgia(1, p1, m1, "s1", 8, 10));
        cirurgia.cancelarProcedimento();
        assertThrows(AtendimentoIndisponivelException.class, () -> cadastrar("C", 2, p1, m2, "s2", 8, 10));
        assertEquals(SituacaoProcedimento.AGENDADO, cirurgias().listarProcedimentos().get(0).getSituacao());
        cirurgias().cancelarProcedimento(1);
        cadastrar("C", 2, p1, m1, "s2", 8, 10);
        cadastrar("S", 3, p2, m2, "s1", 8, 10);
        assertThrows(IllegalStateException.class, () -> cirurgias().iniciarProcedimento(1));
        assertEquals(SituacaoProcedimento.CANCELADO, cirurgias().listarProcedimentos().get(0).getSituacao());
    }

    @Test
    void concluidosContinuamBloqueandoETransicoesIgnoramSomenteProprioRegistro() {
        var consulta = consultas().cadastrar(consulta(p1, m1, 8, 10));
        for (String situacao : List.of("CONFIRMADA", "EM_ATENDIMENTO", "CONCLUIDA")) {
            consultas().alterarSituacao(consulta.id(), new AlteracaoSituacao(situacao));
        }
        assertThrows(AtendimentoIndisponivelException.class, () -> cadastrar("S", 1, p1, m1, "s1", 8, 10));
        cadastrar("S", 1, p1, m1, "s1", 10, 12);
        cirurgias().iniciarProcedimento(1);
        cirurgias().concluirProcedimento(1);
        assertThrows(AtendimentoIndisponivelException.class, () -> cadastrar("C", 2, p1, m1, "s2", 10, 12));
        assertEquals(2, totalRegistros());
    }

    @Test
    void idsIguaisEmModulosDistintosNaoSaoIgnorados() {
        var consulta = consultas().cadastrar(consulta(p1, m1, 8, 10));
        jdbc.update("UPDATE atendimentos SET id = ? WHERE id = ?", "1", consulta.id());
        cadastrar("S", 1, p1, m1, "s1", 10, 12);
        consultas().alterarSituacao("1", new AlteracaoSituacao("CONFIRMADA"));
        // Simula um conflito legado: nenhuma nova transição pode perpetuá-lo ignorando o outro módulo.
        jdbc.update("UPDATE procedimentos_cirurgicos SET inicio_previsto = ?, fim_previsto = ? WHERE id = ?",
                dia.atTime(9, 0), dia.atTime(11, 0), 1);
        assertThrows(AtendimentoIndisponivelException.class, () -> consultas().alterarSituacao("1", new AlteracaoSituacao("EM_ATENDIMENTO")));
        assertThrows(AtendimentoIndisponivelException.class, () -> cirurgias().iniciarProcedimento(1));
        assertEquals("CONFIRMADA", consultas().buscar("1").situacao());
        var cirurgia = cirurgias().listarProcedimentos().get(0);
        assertEquals(SituacaoProcedimento.AGENDADO, cirurgia.getSituacao());
        assertNull(cirurgia.getDataHoraInicio());
    }

    @Test
    void emergenciasNaoOcupamIntervaloENaoExigemTermino() {
        cadastrar("S", 1, p1, m1, "s1", 8, 10);
        var emergencia = consultas().cadastrar(new CadastroConsulta("EMERGENCIA", dia, dia.atTime(8, 0).toLocalTime(),
                p1, m1, null, null, null, "CRITICA", null));
        consultas().alterarSituacao(emergencia.id(), new AlteracaoSituacao("EM_ATENDIMENTO"));
        consultas().alterarSituacao(emergencia.id(), new AlteracaoSituacao("CONCLUIDA"));
        assertNull(consultas().buscar(emergencia.id()).dataHoraFim());
        assertEquals("CONCLUIDA", consultas().buscar(emergencia.id()).situacao());
    }

    @Test
    void reaplicarSchemaPreservaLinhaDeBloqueioEReservas() {
        cadastrar("S", 1, p1, m1, "s1", 8, 10);
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(banco);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM hospital_lock WHERE id = 2", Integer.class));
        assertThrows(AtendimentoIndisponivelException.class, () -> cadastrar("C", 2, p1, m1, "s1", 8, 10));
        assertEquals(1, totalRegistros());
    }

    @Test
    void recusaIsolamentoQuePoderiaUsarFotografiaAnteriorAoBloqueio() {
        var transacao = new TransactionTemplate(new DataSourceTransactionManager(banco));
        transacao.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        assertThrows(IllegalStateException.class, () -> transacao.executeWithoutResult(status -> cadastrar("C", 1, p1, m1, "s1", 8, 10)));
        assertEquals(0, totalRegistros());
    }
}
