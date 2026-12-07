package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.consulta.*;
import com.example.TrabalhoSH.api.paciente.*;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.atendimento.*;
import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.dominio.paciente.Endereco;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import com.example.TrabalhoSH.model.*;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class PersistenciaAtendimentosTest {
    private EmbeddedDatabase banco;
    private JdbcTemplate jdbc;
    private String pacienteId;
    private String profissionalId;
    private final LocalDate dia = LocalDate.of(2026, 12, 10);

    @BeforeEach
    void preparar() {
        banco = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).addScript("schema.sql").build();
        jdbc = new JdbcTemplate(banco);
        pacienteId = new PacienteService(jdbc).cadastrar(new CadastroPaciente("Ana", "52998224725",
                LocalDate.of(2000, 1, 1), "31999999999", "ana@exemplo.com",
                new Endereco("Rua A", "10", null, "Centro", "Belo Horizonte", "MG", "30100000"))).id();
        var entrada = new ProfissionalSaudeRequest();
        entrada.setTipo("cirurgiao");
        entrada.setNome("Helena");
        entrada.setEspecialidade("Cardiologia");
        entrada.setRegistroProfissional("CRM 123");
        profissionalId = new ProfissionalSaudeService(jdbc).cadastrar(entrada).getId();
        cirurgias().cadastrarSala(new SalaCirurgica("sala-A", "101", 1));
    }

    @AfterEach
    void encerrar() {
        if (banco != null) banco.shutdown();
    }

    @ParameterizedTest
    @EnumSource(ModalidadeConsulta.class)
    void recuperaTodosOsCamposDaModalidadeEmNovaInstancia(ModalidadeConsulta modalidade) {
        var entrada = entrada(modalidade.name(), 10, "ALTA");
        var gravado = consultas().cadastrar(entrada);
        var recuperado = consultas().buscar(gravado.id());
        assertEquals(gravado, recuperado);
        assertEquals(pacienteId, recuperado.pacienteId());
        assertEquals(profissionalId, recuperado.medicoResponsavelId());
        assertEquals(entrada.horario(), recuperado.horario());
        if (modalidade == ModalidadeConsulta.EMERGENCIA) {
            assertNull(recuperado.dataHoraFim());
            assertEquals(PrioridadeEmergencia.ALTA, recuperado.prioridade());
            assertEquals("AGUARDANDO_AVALIACAO", recuperado.situacao());
        } else {
            assertEquals(entrada.dataHoraFim(), recuperado.dataHoraFim());
            assertEquals("Observação d'Ávila", recuperado.observacoes());
            if (modalidade == ModalidadeConsulta.ROTINA) assertEquals("Retorno", recuperado.motivo());
            else assertEquals("Cardiologia", recuperado.especialidade());
        }
    }

    @ParameterizedTest
    @EnumSource(SituacaoConsulta.class)
    void preservaCadaSituacaoDeConsultaSemReexecutarTransicoes(SituacaoConsulta destino) {
        var registro = consultas().cadastrar(entrada("ESPECIALIZADA", 10, null));
        if (destino == SituacaoConsulta.CANCELADA || destino == SituacaoConsulta.NAO_COMPARECEU) {
            consultas().alterarSituacao(registro.id(), new AlteracaoSituacao(destino.name()));
        } else if (destino != SituacaoConsulta.AGENDADA) {
            consultas().alterarSituacao(registro.id(), new AlteracaoSituacao("CONFIRMADA"));
            if (destino != SituacaoConsulta.CONFIRMADA) {
                consultas().alterarSituacao(registro.id(), new AlteracaoSituacao("EM_ATENDIMENTO"));
                if (destino == SituacaoConsulta.CONCLUIDA) {
                    consultas().alterarSituacao(registro.id(), new AlteracaoSituacao("CONCLUIDA"));
                }
            }
        }
        // A leitura histórica não depende da especialidade atual nem refaz o início.
        jdbc.update("UPDATE profissionais SET especialidade = ? WHERE id = ?", "Ortopedia", profissionalId);
        assertEquals(destino.name(), consultas().buscar(registro.id()).situacao());
        assertEquals(registro.dataHoraFim(), consultas().buscar(registro.id()).dataHoraFim());
    }

    @ParameterizedTest
    @EnumSource(SituacaoEmergencia.class)
    void preservaCadaSituacaoDaEmergenciaSemTermino(SituacaoEmergencia destino) {
        var registro = consultas().cadastrar(entrada("EMERGENCIA", 10, "CRITICA"));
        if (destino != SituacaoEmergencia.AGUARDANDO_AVALIACAO) {
            consultas().alterarSituacao(registro.id(), new AlteracaoSituacao("EM_ATENDIMENTO"));
            if (destino == SituacaoEmergencia.CONCLUIDA) {
                consultas().alterarSituacao(registro.id(), new AlteracaoSituacao("CONCLUIDA"));
            }
        }
        assertEquals(destino.name(), consultas().buscar(registro.id()).situacao());
        assertNull(consultas().buscar(registro.id()).dataHoraFim());
    }

    @Test
    void filtrosPrioridadesIndicadoresEConflitosUsamDadosRecuperados() {
        var rotina = consultas().cadastrar(entrada("ROTINA", 10, null));
        for (String situacao : List.of("CONFIRMADA", "EM_ATENDIMENTO", "CONCLUIDA")) {
            consultas().alterarSituacao(rotina.id(), new AlteracaoSituacao(situacao));
        }
        var baixa = consultas().cadastrar(entrada("EMERGENCIA", 8, "BAIXA"));
        var critica = consultas().cadastrar(entrada("EMERGENCIA", 9, "CRITICA"));
        var novo = consultas();
        assertEquals(List.of(rotina.id(), baixa.id(), critica.id()), novo.listar().stream().map(ConsultaResposta::id).toList());
        assertEquals(List.of(critica.id(), baixa.id()), novo.listarEmergencias(pacienteId, profissionalId, null)
                .stream().map(ConsultaResposta::id).toList());
        assertEquals(List.of(rotina.id()), novo.listar(pacienteId, profissionalId, "CONCLUIDA")
                .stream().map(ConsultaResposta::id).toList());
        assertEquals(1, novo.contarRealizadas(dia, dia).quantidade());
        assertEquals(List.of(new QuantidadeModalidadeResposta(ModalidadeConsulta.ROTINA, 1),
                new QuantidadeModalidadeResposta(ModalidadeConsulta.ESPECIALIZADA, 0),
                new QuantidadeModalidadeResposta(ModalidadeConsulta.EMERGENCIA, 2)), novo.contarPorModalidade(null));
        assertThrows(AtendimentoIndisponivelException.class, () -> novo.cadastrar(entrada("ROTINA", 10, null)));
        assertThrows(AtendimentoIndisponivelException.class, () -> cirurgias().reservarSala(procedimento(1, 10)));
        assertEquals(3, consultas().listar().size());
        assertTrue(cirurgias().listarProcedimentos().isEmpty());
    }

    @Test
    void rejeitaTransicoesECadastrosInvalidosPreservandoBanco() {
        var consulta = consultas().cadastrar(entrada("ROTINA", 10, null));
        assertThrows(IllegalStateException.class, () -> consultas().alterarSituacao(consulta.id(), new AlteracaoSituacao("CONCLUIDA")));
        assertEquals(consulta, consultas().buscar(consulta.id()));
        var emergencia = consultas().cadastrar(entrada("EMERGENCIA", 11, "ALTA"));
        assertThrows(IllegalStateException.class, () -> consultas().alterarSituacao(emergencia.id(), new AlteracaoSituacao("CONCLUIDA")));
        assertEquals(emergencia, consultas().buscar(emergencia.id()));
        jdbc.update("UPDATE profissionais SET especialidade = ? WHERE id = ?", "Ortopedia", profissionalId);
        assertThrows(IllegalArgumentException.class, () -> consultas().cadastrar(entrada("ESPECIALIZADA", 12, null)));
        assertEquals(2, consultas().listar().size());
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> consultas().buscar("ausente")).getStatusCode().value());
    }

    @ParameterizedTest
    @EnumSource(SituacaoProcedimento.class)
    void recuperaCirurgiaComCamposAssociacoesSituacaoEDatasEfetivas(SituacaoProcedimento destino) {
        var gravado = cirurgias().reservarSala(procedimento(17, 10));
        ProcedimentoCirurgico esperado = gravado;
        switch (destino) {
            case EM_ANDAMENTO -> esperado = cirurgias().iniciarProcedimento(17);
            case CONCLUIDO -> {
                cirurgias().iniciarProcedimento(17);
                esperado = cirurgias().concluirProcedimento(17);
            }
            case CANCELADO -> esperado = cirurgias().cancelarProcedimento(17);
            case AGENDADO -> { }
        }
        var recuperado = cirurgias().listarProcedimentos().get(0);
        assertNotSame(gravado, recuperado);
        assertNotSame(gravado.getPaciente(), recuperado.getPaciente());
        assertNotSame(gravado.getCirurgiao(), recuperado.getCirurgiao());
        assertNotSame(gravado.getSalaCirurgica(), recuperado.getSalaCirurgica());
        assertEquals(17, recuperado.getId());
        assertEquals(pacienteId, recuperado.getPaciente().getId());
        assertEquals(profissionalId, recuperado.getCirurgiao().getId());
        assertEquals("sala-A", recuperado.getSalaCirurgica().getId());
        assertEquals("Procedimento d'Ávila", recuperado.getDescricao());
        assertEquals("Cardiologia", recuperado.getTipo());
        assertEquals("Pré", recuperado.getObservacoesPreOperatorias());
        assertEquals("Pós", recuperado.getObservacoesPosOperatorias());
        assertEquals(gravado.getDataHoraPrevista(), recuperado.getDataHoraPrevista());
        assertEquals(gravado.getDataHoraFimPrevista(), recuperado.getDataHoraFimPrevista());
        assertEquals(esperado.getDataHoraInicio(), recuperado.getDataHoraInicio());
        assertEquals(esperado.getDataHoraFim(), recuperado.getDataHoraFim());
        assertEquals(destino, recuperado.getSituacao());
        if (destino == SituacaoProcedimento.EM_ANDAMENTO || destino == SituacaoProcedimento.CONCLUIDO) {
            assertNotNull(recuperado.getDataHoraInicio());
        }
        if (destino == SituacaoProcedimento.CONCLUIDO) assertNotNull(recuperado.getDataHoraFim());
        gravado.setDescricao("Não salvo");
        assertEquals("Procedimento d'Ávila", cirurgias().listarProcedimentos().get(0).getDescricao());
    }

    @Test
    void reservasECancelamentoUsamBancoERejeicoesNaoAlteramRegistros() {
        cirurgias().reservarSala(procedimento(9, 10));
        assertThrows(ResponseStatusException.class, () -> cirurgias().reservarSala(procedimento(2, 10)));
        assertThrows(IllegalStateException.class, () -> cirurgias().concluirProcedimento(9));
        var antes = cirurgias().listarProcedimentos().get(0);
        assertEquals(SituacaoProcedimento.AGENDADO, antes.getSituacao());
        assertNull(antes.getDataHoraInicio());
        assertNull(antes.getDataHoraFim());
        cirurgias().cancelarProcedimento(9);
        cirurgias().reservarSala(procedimento(2, 10));
        assertEquals(List.of(9, 2), cirurgias().listarProcedimentos().stream().map(ProcedimentoCirurgico::getId).toList());
        assertThrows(IllegalStateException.class, () -> cirurgias().iniciarProcedimento(9));
        assertEquals(SituacaoProcedimento.CANCELADO, cirurgias().listarProcedimentos().get(0).getSituacao());
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> cirurgias().cancelarProcedimento(999)).getStatusCode().value());
    }

    @Test
    void chavesEstrangeirasERestricoesImpedemAssociacoesInvalidas() {
        var atendimento = consultas().cadastrar(entrada("ROTINA", 8, null));
        cirurgias().reservarSala(procedimento(1, 10));
        for (String tabela : List.of("atendimentos", "procedimentos_cirurgicos")) {
            assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE " + tabela + " SET paciente_id = ?", "ausente"));
        }
        assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE atendimentos SET profissional_id = ?", "ausente"));
        assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE procedimentos_cirurgicos SET cirurgiao_id = ?", "ausente"));
        assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE procedimentos_cirurgicos SET sala_id = ?", "ausente"));
        assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE atendimentos SET situacao = ?", "AGUARDANDO_AVALIACAO"));
        assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE atendimentos SET data_hora_fim = NULL"));
        assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE procedimentos_cirurgicos SET fim_previsto = inicio_previsto"));
        assertEquals(atendimento, consultas().buscar(atendimento.id()));
        assertEquals(pacienteId, cirurgias().listarProcedimentos().get(0).getPaciente().getId());
    }

    @Test
    void reaplicarSchemaPreservaHistoricoCompleto() {
        var consulta = consultas().cadastrar(entrada("ROTINA", 8, null));
        var cancelada = consultas().alterarSituacao(consulta.id(), new AlteracaoSituacao("CANCELADA"));
        var emergencia = consultas().cadastrar(entrada("EMERGENCIA", 9, "ALTA"));
        cirurgias().reservarSala(procedimento(1, 10));
        cirurgias().iniciarProcedimento(1);
        var concluido = cirurgias().concluirProcedimento(1);
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(banco);
        assertEquals(List.of(cancelada, emergencia), consultas().listar());
        var recuperado = cirurgias().listarProcedimentos().get(0);
        assertEquals(SituacaoProcedimento.CONCLUIDO, recuperado.getSituacao());
        assertEquals(concluido.getDataHoraInicio(), recuperado.getDataHoraInicio());
        assertEquals(concluido.getDataHoraFim(), recuperado.getDataHoraFim());
    }

    private CadastroConsulta entrada(String modalidade, int hora, String prioridade) {
        var inicio = dia.atTime(hora, 0, 0, 123456789);
        return new CadastroConsulta(modalidade, dia, inicio.toLocalTime(), pacienteId, profissionalId,
                "Retorno", "Observação d'Ávila", "Cardiologia", prioridade,
                modalidade.equals("EMERGENCIA") ? null : inicio.plusHours(1));
    }

    private ProcedimentoCirurgico procedimento(int id, int hora) {
        return new ProcedimentoCirurgico(id, new PacienteService(jdbc).obter(pacienteId),
                (Cirurgiao) new ProfissionalSaudeService(jdbc).obter(profissionalId),
                "Procedimento d'Ávila", "Cardiologia", "Pré", "Pós",
                dia.atTime(hora, 0, 0, 123456789), null, null,
                new SalaCirurgica("sala-A", "101", 1), dia.atTime(hora + 1, 0, 0, 123456789));
    }

    private ConsultaService consultas() {
        var novoJdbc = new JdbcTemplate(banco);
        return new ConsultaService(new PacienteService(novoJdbc), new ProfissionalSaudeService(novoJdbc), novoJdbc);
    }

    private ProcedimentoCirurgicoService cirurgias() {
        var novoJdbc = new JdbcTemplate(banco);
        return new ProcedimentoCirurgicoService(new PacienteService(novoJdbc),
                new ProfissionalSaudeService(novoJdbc), novoJdbc);
    }
}
