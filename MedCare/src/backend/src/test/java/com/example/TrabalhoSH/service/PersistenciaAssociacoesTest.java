package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.consulta.CadastroConsulta;
import com.example.TrabalhoSH.api.consulta.ConsultaService;
import com.example.TrabalhoSH.api.internacao.CadastroInternacao;
import com.example.TrabalhoSH.api.internacao.InternacaoService;
import com.example.TrabalhoSH.api.paciente.CadastroPaciente;
import com.example.TrabalhoSH.api.paciente.PacienteService;
import com.example.TrabalhoSH.api.quarto.CadastroQuarto;
import com.example.TrabalhoSH.api.quarto.QuartoService;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.dominio.internacao.TipoQuarto;
import com.example.TrabalhoSH.dominio.paciente.Endereco;
import com.example.TrabalhoSH.model.*;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@org.springframework.boot.test.context.SpringBootTest(webEnvironment = org.springframework.boot.test.context.SpringBootTest.WebEnvironment.MOCK)
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class PersistenciaAssociacoesTest {
    @org.springframework.beans.factory.annotation.Autowired
    private JdbcTemplate jdbc;

    @Test
    void associacoesUsamProfissionalESalaRecuperadosSemDuplicarCadastros() {
        var profissional = new ProfissionalSaudeService(jdbc).cadastrar(profissional("cirurgiao"));
        var pacientes = new PacienteService(jdbc);
        var paciente = pacientes.cadastrar(new CadastroPaciente("Ana", "52998224725", LocalDate.of(2000, 1, 1),
                "31999999999", "ana@exemplo.com", new Endereco("Rua A", "10", null,
                "Centro", "Belo Horizonte", "MG", "30100000")));
        var profissionais = new ProfissionalSaudeService(new JdbcTemplate(jdbc.getDataSource()));
        var quartos = new QuartoService(jdbc);
        var quarto = quartos.cadastrar(new CadastroQuarto("101", 1, TipoQuarto.UTI, 1));
        var internacoes = new InternacaoService(jdbc, pacientes, quartos, profissionais);
        var transacao = new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));
        var internacao = transacao.execute(status -> internacoes.cadastrar(new CadastroInternacao(
                paciente.id(), profissional.getId(), quarto.id(), LocalDate.now(), null, null)));
        assertNotNull(internacao);
        assertEquals(profissional.getId(), internacao.medicoResponsavelId());
        assertEquals(profissional.getId(), new InternacaoService(jdbc, pacientes, quartos,
                new ProfissionalSaudeService(new JdbcTemplate(jdbc.getDataSource()))).buscar(internacao.id()).medicoResponsavelId());

        var consultas = new ConsultaService(pacientes, profissionais, jdbc);
        var dia = LocalDate.of(2026, 12, 10);
        var consulta = consultas.cadastrar(new CadastroConsulta("ESPECIALIZADA", dia, dia.atTime(8, 0).toLocalTime(),
                paciente.id(), profissional.getId(), null, null, "Cardiologia", null, dia.atTime(9, 0)));
        assertEquals(profissional.getId(), consulta.medicoResponsavelId());
        cirurgias().cadastrarSala(new SalaCirurgica("s1", "101", 1));
        var cirurgias = new ProcedimentoCirurgicoService(consultas, pacientes, profissionais, new JdbcTemplate(jdbc.getDataSource()));
        var procedimento = new ProcedimentoCirurgico(1, pacientes.obter(paciente.id()),
                (Cirurgiao) profissionais.obter(profissional.getId()), "Cirurgia", "Cardiologia", null, null,
                dia.atTime(10, 0), null, null, new SalaCirurgica("s1", "Dado não cadastrado", 9), dia.atTime(11, 0));
        var reservado = cirurgias.reservarSala(procedimento);
        assertEquals("101", reservado.getSalaCirurgica().getNumero());
        assertEquals(profissional.getId(), reservado.getCirurgiao().getId());
        assertEquals(1, profissionais.listar().size());
        assertEquals(1, pacientes.listar().size());
        assertEquals(1, cirurgias.listarSalas().size());
        var salaAusente = new ProcedimentoCirurgico(2, pacientes.obter(paciente.id()),
                (Cirurgiao) profissionais.obter(profissional.getId()), "Cirurgia", "Cardiologia", null, null,
                dia.atTime(12, 0), null, null, new SalaCirurgica("ausente", "102", 1), dia.atTime(13, 0));
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> cirurgias.reservarSala(salaAusente)).getStatusCode().value());
        assertEquals(1, cirurgias.listarProcedimentos().size());
    }

    private ProcedimentoCirurgicoService cirurgias() {
        var jdbcNovo = new JdbcTemplate(jdbc.getDataSource());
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
