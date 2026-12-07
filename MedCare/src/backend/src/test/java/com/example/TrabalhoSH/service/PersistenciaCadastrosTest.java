package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.consulta.ConsultaService;
import com.example.TrabalhoSH.api.paciente.PacienteService;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.model.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.embedded.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class PersistenciaCadastrosTest {
    private EmbeddedDatabase banco;
    private JdbcTemplate jdbc;

    @BeforeEach
    void preparar() {
        banco = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).addScript("schema.sql").build();
        jdbc = new JdbcTemplate(banco);
    }

    @AfterEach
    void encerrar() {
        if (banco != null) banco.shutdown();
    }

    @ParameterizedTest
    @CsvSource({"clinicoGeral,ClinicoGeral", "especialista,Especialista", "cirurgiao,Cirurgiao"})
    void novaInstanciaRecuperaCategoriaIdentidadeETodosOsCampos(String tipo, String classe) {
        var gravado = new ProfissionalSaudeService(jdbc).cadastrar(profissional(tipo));
        var novo = new ProfissionalSaudeService(new JdbcTemplate(banco));
        var recuperado = novo.obter(gravado.getId());
        assertNotSame(gravado, recuperado);
        assertEquals(classe, recuperado.getClass().getSimpleName());
        assertEquals(gravado.getId(), recuperado.getId());
        assertEquals("D'Ávila", recuperado.getNome());
        assertEquals("CRM 123", recuperado.getRegistroProfissional());
        assertEquals("Cardiologia", recuperado.getEspecialidade());
        assertEquals("31999999999", recuperado.getTelefone());
        assertEquals("medico@exemplo.com", recuperado.getEmail());
        gravado.setNome("Alteração apenas no objeto");
        assertEquals("D'Ávila", novo.obter(gravado.getId()).getNome());
        assertEquals(java.util.List.of(gravado.getId()), novo.listar().stream().map(ProfissionalSaude::getId).toList());
        if (recuperado instanceof Cirurgiao) {
            assertDoesNotThrow(() -> novo.validarHabilitacaoCirurgica(recuperado));
        }
    }

    @Test
    void preservaCamposOpcionaisNulosEOrdemDeCadastro() {
        var service = new ProfissionalSaudeService(jdbc);
        var entrada = new ProfissionalSaudeRequest();
        entrada.setTipo("clinicoGeral");
        var primeiro = service.cadastrar(entrada);
        var segundo = service.cadastrar(profissional("especialista"));
        var novo = new ProfissionalSaudeService(new JdbcTemplate(banco));
        var recuperado = novo.obter(primeiro.getId());
        assertNull(recuperado.getNome());
        assertNull(recuperado.getEspecialidade());
        assertNull(recuperado.getRegistroProfissional());
        assertNull(recuperado.getTelefone());
        assertNull(recuperado.getEmail());
        assertEquals(java.util.List.of(primeiro.getId(), segundo.getId()),
                novo.listar().stream().map(ProfissionalSaude::getId).toList());
    }

    @Test
    void salasPersistemComIdTextualERejeitamDuplicidade() {
        var primeira = new SalaCirurgica("sala-A'1", "Centro A", -1);
        cirurgias().cadastrarSala(primeira);
        cirurgias().cadastrarSala(new SalaCirurgica("002", "Centro B", 2));
        var novo = cirurgias();
        var salas = novo.listarSalas();
        assertEquals(java.util.List.of("sala-A'1", "002"), salas.stream().map(SalaCirurgica::getId).toList());
        assertNotSame(primeira, salas.get(0));
        assertEquals("Centro A", salas.get(0).getNumero());
        assertEquals(-1, salas.get(0).getAndar());
        var erro = assertThrows(ResponseStatusException.class,
                () -> novo.cadastrarSala(new SalaCirurgica("sala-A'1", "Outro", 9)));
        assertEquals(409, erro.getStatusCode().value());
        assertEquals("Centro A", novo.listarSalas().get(0).getNumero());
    }

    @Test
    void reaplicarSchemaPreservaCadastros() {
        var profissional = new ProfissionalSaudeService(jdbc).cadastrar(profissional("cirurgiao"));
        cirurgias().cadastrarSala(new SalaCirurgica("s1", "101", 1));
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(banco);
        assertEquals(profissional.getId(), new ProfissionalSaudeService(new JdbcTemplate(banco)).obter(profissional.getId()).getId());
        assertEquals("s1", cirurgias().listarSalas().get(0).getId());
    }

    @Test
    void profissionalInexistenteContinua404ESemFallbackQuandoBancoFalha() throws Exception {
        var service = new ProfissionalSaudeService(jdbc);
        for (String id : new String[]{"inexistente", "' OR '1'='1", null}) {
            assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.obter(id)).getStatusCode().value());
        }
        try (var conexao = banco.getConnection()) {
            var jdbcConexao = new JdbcTemplate(new SingleConnectionDataSource(conexao, true));
            var profissionalService = new ProfissionalSaudeService(jdbcConexao);
            profissionalService.cadastrar(profissional("cirurgiao"));
            var pacientes = new PacienteService(jdbcConexao);
            var salas = new ProcedimentoCirurgicoService(new ConsultaService(pacientes, profissionalService, jdbcConexao),
                    pacientes, profissionalService, jdbcConexao);
            salas.cadastrarSala(new SalaCirurgica("s1", "101", 1));
            // Simula perda da conexão sem alterar ou apagar o banco de teste.
            conexao.close();
            assertThrows(DataAccessException.class, profissionalService::listar);
            assertThrows(DataAccessException.class, salas::listarSalas);
        }
    }

    @Test
    void schemaRejeitaCategoriaDesconhecida() {
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "INSERT INTO profissionais (id, categoria) VALUES (?, ?)", "p1", "INVALIDA"));
        assertTrue(new ProfissionalSaudeService(jdbc).listar().isEmpty());
    }

    private ProcedimentoCirurgicoService cirurgias() {
        var jdbcNovo = new JdbcTemplate(banco);
        var pacientes = new PacienteService(jdbcNovo);
        var profissionais = new ProfissionalSaudeService(jdbcNovo);
        return new ProcedimentoCirurgicoService(new ConsultaService(pacientes, profissionais, jdbcNovo), pacientes, profissionais, jdbcNovo);
    }

    private ProfissionalSaudeRequest profissional(String tipo) {
        var entrada = new ProfissionalSaudeRequest();
        entrada.setTipo(tipo);
        entrada.setNome("D'Ávila");
        entrada.setRegistroProfissional("CRM 123");
        entrada.setEspecialidade("Cardiologia");
        entrada.setTelefone("31999999999");
        entrada.setEmail("medico@exemplo.com");
        return entrada;
    }
}
