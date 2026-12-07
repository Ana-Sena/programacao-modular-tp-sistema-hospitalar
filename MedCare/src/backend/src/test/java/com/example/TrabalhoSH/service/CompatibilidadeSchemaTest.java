package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.consulta.*;
import com.example.TrabalhoSH.api.internacao.*;
import com.example.TrabalhoSH.api.paciente.*;
import com.example.TrabalhoSH.api.quarto.*;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.dominio.internacao.TipoQuarto;
import com.example.TrabalhoSH.dominio.paciente.Endereco;
import com.example.TrabalhoSH.model.*;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

class CompatibilidadeSchemaTest {
    @Test
    void ampliaBaseDaEtapa2SemPerderCadastrosOuInternacoes() {
        var config = new HikariConfig();
        config.setJdbcUrl("jdbc:h2:mem:compatibilidade-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=0");
        config.setUsername("sa");
        config.setPassword("");
        // Mesmo pool JDBC da aplicação, exclusivamente sobre um banco de teste em memória.
        try (var banco = new HikariDataSource(config)) {
            new ResourceDatabasePopulator(new ClassPathResource("schema-etapa2.sql")).execute(banco);
            var jdbc = new JdbcTemplate(banco);
            var pacientes = new PacienteService(jdbc);
            var profissionais = new ProfissionalSaudeService(jdbc);
            var quartos = new QuartoService(jdbc);
            var paciente = pacientes.cadastrar(new CadastroPaciente("Ana", "52998224725", LocalDate.of(2000, 1, 1),
                    "31999999999", "ana@exemplo.com", new Endereco("Rua A", "10", null,
                    "Centro", "Belo Horizonte", "MG", "30100000")));
            var entrada = new ProfissionalSaudeRequest();
            entrada.setTipo("cirurgiao");
            entrada.setNome("Helena");
            entrada.setEspecialidade("Cardiologia");
            entrada.setRegistroProfissional("CRM 123");
            var profissional = profissionais.cadastrar(entrada);
            var quarto = quartos.cadastrar(new CadastroQuarto("101", 1, TipoQuarto.UTI, 1));
            var consultas = new ConsultaService(pacientes, profissionais, jdbc);
            var cirurgias = new ProcedimentoCirurgicoService(pacientes, profissionais, jdbc);
            cirurgias.cadastrarSala(new SalaCirurgica("s1", "101", 1));
            var internacoes = new InternacaoService(jdbc, pacientes, quartos, profissionais);
            var internacao = new TransactionTemplate(new DataSourceTransactionManager(banco)).execute(status ->
                    internacoes.cadastrar(new CadastroInternacao(paciente.id(), profissional.getId(), quarto.id(),
                            LocalDate.now(), null, "Internação anterior à etapa 3")));
            assertNotNull(internacao);

            new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(banco);
            assertEquals(paciente, new PacienteService(new JdbcTemplate(banco)).buscar(paciente.id()));
            assertEquals(internacao, internacoes.buscar(internacao.id()));
            assertEquals(1, quartos.buscar(quarto.id()).ocupacaoAtual());
            assertEquals(profissional.getId(), profissionais.listar().get(0).getId());
            assertEquals("s1", cirurgias.listarSalas().get(0).getId());
            var dia = LocalDate.of(2026, 12, 10);
            var atendimento = consultas.cadastrar(new CadastroConsulta("EMERGENCIA", dia, dia.atTime(8, 0).toLocalTime(),
                    paciente.id(), profissional.getId(), null, null, null, "ALTA", null));
            cirurgias.reservarSala(new ProcedimentoCirurgico(1, pacientes.obter(paciente.id()), (Cirurgiao) profissional,
                    "Cirurgia", "Cardiologia", null, null, dia.atTime(10, 0), null, null,
                    new SalaCirurgica("s1", "101", 1), dia.atTime(11, 0)));
            new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(banco);
            assertEquals(atendimento, consultas.buscar(atendimento.id()));
            assertEquals(1, cirurgias.listarProcedimentos().size());
            assertEquals(internacao, internacoes.buscar(internacao.id()));
        }
    }
}
