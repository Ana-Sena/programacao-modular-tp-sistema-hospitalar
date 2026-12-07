package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.atendimento.*;
import com.example.TrabalhoSH.api.consulta.*;
import com.example.TrabalhoSH.api.hospital.HospitalErros;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AtendimentosIntegradosTest extends AgendaTesteBase {
    private MockMvc mvc;

    @BeforeEach
    void prepararHttp() {
        mvc = MockMvcBuilders.standaloneSetup(new AtendimentoController(integrado(), indicadores()),
                new ConsultaController(consultas()))
                .setControllerAdvice(new HospitalErros(), new ConsultaErros()).build();
    }

    private AtendimentoIntegradoService integrado() {
        return new AtendimentoIntegradoService(new JdbcTemplate(banco));
    }

    private IndicadorProfissionalService indicadores() {
        return new IndicadorProfissionalService(new JdbcTemplate(banco));
    }

    private void quatroModalidades() {
        consultas().cadastrar(consulta(p1, m1, 8, 9));
        consultas().cadastrar(new CadastroConsulta("ESPECIALIZADA", dia, dia.atTime(9, 0).toLocalTime(),
                p1, m1, null, "Retorno especializado", "Cardiologia", null, dia.atTime(10, 0)));
        consultas().cadastrar(new CadastroConsulta("EMERGENCIA", dia, dia.atTime(9, 30).toLocalTime(),
                p2, m1, null, null, null, "ALTA", null));
        cirurgias().reservarSala(cirurgia(1, p1, m1, "s1", 10, 11));
    }

    @Test
    void contaQuatroModalidadesPorUuidComZeroESemAgruparPorNome() throws Exception {
        quatroModalidades();
        assertDoesNotThrow(() -> java.util.UUID.fromString(m1));
        assertEquals(List.of(new QuantidadeProfissional(m1, "Helena", 4),
                new QuantidadeProfissional(m2, "Helena", 0)), indicadores().contarAtendimentosPorProfissional());
        assertEquals(1, indicadores().contarProcedimentosPorProfissional(cirurgias().listarProcedimentos(), m1));
        assertEquals(0, indicadores().contarProcedimentosPorProfissional(cirurgias().listarProcedimentos(), m2));
        mvc.perform(get("/atendimentos/indicadores/por-profissional")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].profissionalId").value(m1))
                .andExpect(jsonPath("$[0].nome").value("Helena"))
                .andExpect(jsonPath("$[0].quantidade").value(4))
                .andExpect(jsonPath("$[1].profissionalId").value(m2))
                .andExpect(jsonPath("$[1].quantidade").value(0));
    }

    @Test
    void contaTodasAsSituacoesEPreservaContratosAnteriores() throws Exception {
        quatroModalidades();
        var consultas = consultas().listar();
        consultas().alterarSituacao(consultas.get(0).id(), new AlteracaoSituacao("CANCELADA"));
        String especializada = consultas.get(1).id();
        for (String situacao : List.of("CONFIRMADA", "EM_ATENDIMENTO", "CONCLUIDA")) {
            consultas().alterarSituacao(especializada, new AlteracaoSituacao(situacao));
        }
        consultas().alterarSituacao(consultas.get(2).id(), new AlteracaoSituacao("EM_ATENDIMENTO"));
        consultas().alterarSituacao(consultas.get(2).id(), new AlteracaoSituacao("CONCLUIDA"));
        cirurgias().cancelarProcedimento(1);
        assertEquals(4, indicadores().contarAtendimentosPorProfissional().get(0).quantidade());
        mvc.perform(get("/atendimentos/indicadores/por-modalidade")).andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"modalidade":"ROTINA","quantidade":1},{"modalidade":"ESPECIALIZADA","quantidade":1},
                         {"modalidade":"EMERGENCIA","quantidade":1},{"modalidade":"CIRURGIA","quantidade":1}]
                        """));
        mvc.perform(get("/consultas/indicadores/por-modalidade")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/consultas")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3)).andExpect(jsonPath("$[0].data").value(dia.toString()))
                .andExpect(jsonPath("$[0].horario").exists()).andExpect(jsonPath("$[0].id").isString());
        mvc.perform(get("/consultas/indicadores/realizadas").param("dataInicial", dia.toString())
                .param("dataFinal", dia.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidade").value(1));
        mvc.perform(get("/atendimentos/indicadores/por-modalidade").param("situacao", "CONCLUIDA"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].quantidade").value(0))
                .andExpect(jsonPath("$[1].quantidade").value(1)).andExpect(jsonPath("$[2].quantidade").value(1))
                .andExpect(jsonPath("$[3].quantidade").value(0));
    }

    @Test
    void filtrosIndividuaisECombinadosUsamRegistrosRecuperados() throws Exception {
        quatroModalidades();
        assertEquals(3, integrado().listar(p1, null, null, null).size());
        assertEquals(4, integrado().listar(null, m1, null, null).size());
        assertEquals(2, integrado().listar(null, null, "AGENDADA", null).size());
        assertEquals(1, integrado().listar(null, null, null, "EMERGENCIA").size());
        mvc.perform(get("/atendimentos").param("pacienteId", p1).param("medicoResponsavelId", m1)
                .param("situacao", "AGENDADO").param("modalidade", "CIRURGIA"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(1)).andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].pacienteId").value(p1))
                .andExpect(jsonPath("$[0].medicoResponsavelId").value(m1))
                .andExpect(jsonPath("$[0].dataHoraInicio").value("2026-12-10T10:00:00"))
                .andExpect(jsonPath("$[0].dataHoraFim").value("2026-12-10T11:00:00"));
        mvc.perform(get("/atendimentos").param("modalidade", "EMERGENCIA")
                .param("situacao", "AGUARDANDO_AVALIACAO"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].dataHoraFim").isEmpty());
        cirurgias().iniciarProcedimento(1);
        mvc.perform(get("/atendimentos").param("situacao", "EM_ANDAMENTO"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        cirurgias().concluirProcedimento(1);
        mvc.perform(get("/atendimentos").param("situacao", "CONCLUIDO"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].situacao").value("CONCLUIDO"));
        assertEquals(4, integrado().listar(null, null, null, null).size());
    }

    @Test
    void mesmoIdEmTabelasDiferentesNaoColide() throws Exception {
        var consulta = consultas().cadastrar(consulta(p1, m1, 8, 9));
        // Fixture de ID textual legado; não muda a geração UUID dos novos cadastros.
        jdbc.update("UPDATE atendimentos SET id = ? WHERE id = ?", "1", consulta.id());
        cirurgias().reservarSala(cirurgia(1, p1, m1, "s1", 9, 10));
        var registros = integrado().listar(null, null, null, null);
        assertEquals("1", registros.get(0).id());
        assertEquals(1, registros.get(1).id());
        assertEquals(ModalidadeAtendimento.ROTINA, registros.get(0).modalidade());
        assertEquals(ModalidadeAtendimento.CIRURGIA, registros.get(1).modalidade());
        assertEquals(2, indicadores().contarAtendimentosPorProfissional().get(0).quantidade());
        mvc.perform(get("/atendimentos")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].id").isString())
                .andExpect(jsonPath("$[1].id").isNumber());
        assertThrows(UnsupportedOperationException.class, () -> registros.clear());
    }

    @Test
    void zerosEBuscasValidasSemResultados() throws Exception {
        mvc.perform(get("/atendimentos/indicadores/por-modalidade")).andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"modalidade":"ROTINA","quantidade":0},{"modalidade":"ESPECIALIZADA","quantidade":0},
                         {"modalidade":"EMERGENCIA","quantidade":0},{"modalidade":"CIRURGIA","quantidade":0}]
                        """));
        assertTrue(indicadores().contarAtendimentosPorProfissional().stream().allMatch(p -> p.quantidade() == 0));
        mvc.perform(get("/atendimentos")).andExpect(status().isOk()).andExpect(content().json("[]"));
        quatroModalidades();
        mvc.perform(get("/atendimentos").param("pacienteId", "ausente"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/atendimentos").param("medicoResponsavelId", m2))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/atendimentos").param("pacienteId", p2).param("modalidade", "CIRURGIA"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @ParameterizedTest
    @CsvSource({"ROTINA,AGENDADA", "ESPECIALIZADA,CONFIRMADA", "ROTINA,EM_ATENDIMENTO",
            "ROTINA,CONCLUIDA", "ROTINA,CANCELADA", "ROTINA,NAO_COMPARECEU",
            "EMERGENCIA,AGUARDANDO_AVALIACAO", "EMERGENCIA,EM_ATENDIMENTO", "EMERGENCIA,CONCLUIDA",
            "CIRURGIA,AGENDADO", "CIRURGIA,EM_ANDAMENTO", "CIRURGIA,CONCLUIDO", "CIRURGIA,CANCELADO"})
    void aceitaSituacoesReaisSemForcarEnumComum(String modalidade, String situacao) throws Exception {
        mvc.perform(get("/atendimentos").param("modalidade", modalidade).param("situacao", situacao))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @ParameterizedTest
    @CsvSource({"CIRURGIA,CONCLUIDA", "ROTINA,CONCLUIDO", "EMERGENCIA,AGENDADA", "ROTINA,AGUARDANDO_AVALIACAO"})
    void rejeitaSituacaoIncompativelComModalidade(String modalidade, String situacao) throws Exception {
        mvc.perform(get("/atendimentos").param("modalidade", modalidade).param("situacao", situacao))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty());
    }

    @Test
    void rejeitaFiltrosInvalidosComErroPadronizado() throws Exception {
        for (String campo : List.of("pacienteId", "medicoResponsavelId", "situacao", "modalidade")) {
            mvc.perform(get("/atendimentos").param(campo, " "))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        }
        for (String campo : List.of("pacienteId", "medicoResponsavelId")) {
            mvc.perform(get("/atendimentos").param(campo, "0")).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/atendimentos").param("modalidade", "OUTRA")).andExpect(status().isBadRequest());
        for (String situacao : List.of("", "OUTRA", "concluido")) {
            mvc.perform(get("/atendimentos").param("situacao", situacao)).andExpect(status().isBadRequest());
            mvc.perform(get("/atendimentos/indicadores/por-modalidade").param("situacao", situacao))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        }
        assertEquals(0, totalRegistros());
    }
}
