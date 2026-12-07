package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.consulta.*;
import com.example.TrabalhoSH.api.paciente.*;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.dominio.paciente.Endereco;
import com.example.TrabalhoSH.model.*;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.*;

abstract class AgendaTesteBase {
    protected EmbeddedDatabase banco;
    protected JdbcTemplate jdbc;
    protected String p1, p2, m1, m2;
    protected final LocalDate dia = LocalDate.of(2026, 12, 10);

    @BeforeEach
    void prepararAgenda() {
        banco = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).addScript("schema.sql").build();
        jdbc = new JdbcTemplate(banco);
        p1 = paciente("52998224725");
        p2 = paciente("11144477735");
        m1 = medico("CRM 1");
        m2 = medico("CRM 2");
        cirurgias().cadastrarSala(new SalaCirurgica("s1", "101", 1));
        cirurgias().cadastrarSala(new SalaCirurgica("s2", "102", 1));
    }

    @AfterEach
    void encerrarAgenda() {
        if (banco != null) banco.shutdown();
    }

    protected ConsultaService consultas() {
        var conexao = new JdbcTemplate(banco);
        return new ConsultaService(new PacienteService(conexao), new ProfissionalSaudeService(conexao), conexao);
    }

    protected ProcedimentoCirurgicoService cirurgias() {
        var conexao = new JdbcTemplate(banco);
        return new ProcedimentoCirurgicoService(new PacienteService(conexao), new ProfissionalSaudeService(conexao), conexao);
    }

    protected CadastroConsulta consulta(String paciente, String medico, int inicio, int fim) {
        return new CadastroConsulta("ROTINA", dia, dia.atTime(inicio, 0).toLocalTime(), paciente, medico,
                "Retorno", null, null, null, dia.atTime(fim, 0));
    }

    protected ProcedimentoCirurgico cirurgia(int id, String paciente, String medico, String sala, int inicio, int fim) {
        return new ProcedimentoCirurgico(id, new PacienteService(jdbc).obter(paciente),
                (Cirurgiao) new ProfissionalSaudeService(jdbc).obter(medico), "Cirurgia", "Cardiologia",
                null, null, dia.atTime(inicio, 0), null, null, new SalaCirurgica(sala, "101", 1), dia.atTime(fim, 0));
    }

    protected void cadastrar(String modulo, int id, String paciente, String medico, String sala, int inicio, int fim) {
        if (modulo.equals("C")) consultas().cadastrar(consulta(paciente, medico, inicio, fim));
        else cirurgias().reservarSala(cirurgia(id, paciente, medico, sala, inicio, fim));
    }

    protected int totalRegistros() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM atendimentos", Integer.class)
                + jdbc.queryForObject("SELECT COUNT(*) FROM procedimentos_cirurgicos", Integer.class);
    }

    private String paciente(String cpf) {
        return new PacienteService(jdbc).cadastrar(new CadastroPaciente("Ana", cpf, LocalDate.of(2000, 1, 1),
                "31999999999", "ana@exemplo.com", new Endereco("Rua A", "10", null,
                "Centro", "Belo Horizonte", "MG", "30100000"))).id();
    }

    private String medico(String registro) {
        var entrada = new ProfissionalSaudeRequest();
        entrada.setTipo("cirurgiao");
        entrada.setNome("Helena");
        entrada.setRegistroProfissional(registro);
        entrada.setEspecialidade("Cardiologia");
        return new ProfissionalSaudeService(jdbc).cadastrar(entrada).getId();
    }
}
