package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.consulta.*;
import com.example.TrabalhoSH.api.paciente.*;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.dominio.paciente.Endereco;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import com.example.TrabalhoSH.model.*;
import java.time.LocalDate;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TransacoesAtendimentosTest {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ConsultaService consultas;
    @Autowired private ProcedimentoCirurgicoService cirurgias;
    @Autowired private PacienteService pacientes;
    @Autowired private ProfissionalSaudeService profissionais;
    @Autowired private PlatformTransactionManager transacoes;
    private String pacienteId;
    private Cirurgiao cirurgiao;
    private final LocalDate dia = LocalDate.of(2026, 12, 10);

    @BeforeEach
    void preparar() {
        pacienteId = pacientes.cadastrar(new CadastroPaciente("Ana", "52998224725", LocalDate.of(2000, 1, 1),
                "31999999999", "ana@exemplo.com", new Endereco("Rua A", "10", null,
                "Centro", "Belo Horizonte", "MG", "30100000"))).id();
        var entrada = new ProfissionalSaudeRequest();
        entrada.setTipo("cirurgiao");
        entrada.setNome("Helena");
        entrada.setEspecialidade("Cardiologia");
        entrada.setRegistroProfissional("CRM 123");
        cirurgiao = (Cirurgiao) profissionais.cadastrar(entrada);
        cirurgias.cadastrarSala(new SalaCirurgica("s1", "101", 1));
    }

    @Test
    void falhaNaGravacaoPreservaSituacaoAnteriorDaConsulta() {
        var gravada = consultas.cadastrar(entrada());
        jdbc.execute("ALTER TABLE atendimentos ADD CONSTRAINT teste_recusa_confirmacao CHECK (situacao <> 'CONFIRMADA')");
        assertThrows(DataAccessException.class,
                () -> consultas.alterarSituacao(gravada.id(), new AlteracaoSituacao("CONFIRMADA")));
        var novaInstancia = new ConsultaService(new PacienteService(jdbc), new ProfissionalSaudeService(jdbc), jdbc);
        assertEquals(gravada, novaInstancia.buscar(gravada.id()));
    }

    @Test
    void falhaNaGravacaoPreservaSituacaoEDatasDaCirurgia() {
        cirurgias.reservarSala(procedimento());
        jdbc.execute("ALTER TABLE procedimentos_cirurgicos ADD CONSTRAINT teste_recusa_inicio CHECK (situacao <> 'EM_ANDAMENTO')");
        assertThrows(DataAccessException.class, () -> cirurgias.iniciarProcedimento(1));
        var novaInstancia = new ProcedimentoCirurgicoService(pacientes, profissionais, new JdbcTemplate(jdbc.getDataSource()));
        var recuperado = novaInstancia.listarProcedimentos().get(0);
        assertEquals(SituacaoProcedimento.AGENDADO, recuperado.getSituacao());
        assertNull(recuperado.getDataHoraInicio());
        assertNull(recuperado.getDataHoraFim());
    }

    @Test
    void cadastrosParticipamDaTransacaoSemPublicarEstadoEmMemoria() {
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transacoes).executeWithoutResult(status -> {
            consultas.cadastrar(entrada());
            cirurgias.reservarSala(procedimento());
            throw new IllegalStateException("Falha após as gravações de teste");
        }));
        assertTrue(consultas.listar().isEmpty());
        assertTrue(cirurgias.listarProcedimentos().isEmpty());
        assertEquals(1, pacientes.listar().size());
        assertEquals(1, profissionais.listar().size());
        assertEquals(1, cirurgias.listarSalas().size());
    }

    private CadastroConsulta entrada() {
        return new CadastroConsulta("ROTINA", dia, dia.atTime(8, 0).toLocalTime(), pacienteId, cirurgiao.getId(),
                "Retorno", null, null, null, dia.atTime(9, 0));
    }

    private ProcedimentoCirurgico procedimento() {
        return new ProcedimentoCirurgico(1, pacientes.obter(pacienteId), cirurgiao, "Cirurgia", "Cardiologia",
                null, null, dia.atTime(10, 0), null, null, new SalaCirurgica("s1", "101", 1), dia.atTime(11, 0));
    }
}
