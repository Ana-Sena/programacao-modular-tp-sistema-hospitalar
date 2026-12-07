
package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.model.ProcedimentoCirurgico;
import com.example.TrabalhoSH.model.Cirurgiao;
import com.example.TrabalhoSH.api.consulta.ConsultaService;
import com.example.TrabalhoSH.api.paciente.CadastroPaciente;
import com.example.TrabalhoSH.api.paciente.PacienteService;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.paciente.Endereco;
import org.junit.jupiter.api.AfterEach;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ProcedimentoCirurgicoServiceTest {

    private ProcedimentoCirurgicoService service;
    private EmbeddedDatabase banco;
    private PacienteService pacientes;
    private ProfissionalSaudeService profissionais;
    private SalaCirurgica sala1;
    private SalaCirurgica sala2;

    @BeforeEach
    void configurar() {
        banco = new EmbeddedDatabaseBuilder()
                .generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2)
                .addScript("schema.sql")
                .build();
        var jdbc = new JdbcTemplate(banco);
        pacientes = new PacienteService(jdbc);
        profissionais = new ProfissionalSaudeService(jdbc);
        var consultas = new ConsultaService(pacientes, profissionais, jdbc);
        service = new ProcedimentoCirurgicoService(consultas, pacientes, profissionais, jdbc);

        sala1 = new SalaCirurgica("1", "101", 1);
        sala2 = new SalaCirurgica("2", "102", 1);

        service.cadastrarSala(sala1);
        service.cadastrarSala(sala2);
    }

    @AfterEach
    void encerrar() {
        if (banco != null) {
            banco.shutdown();
        }
    }

    private ProcedimentoCirurgico criarProcedimento(
            int id,
            SalaCirurgica sala,
            LocalDateTime inicio,
            LocalDateTime fim) {

        // Recursos distintos isolam a regra de reserva da sala em cada procedimento.
        String cpf = id == 1 ? "52998224725" : "11144477735";
        var paciente = pacientes.cadastrar(new CadastroPaciente("Paciente " + id, cpf,
                LocalDate.of(2000, 1, 1), "31999999999", "paciente@exemplo.com",
                new Endereco("Rua A", "10", null, "Centro", "Belo Horizonte", "MG", "30100000")));
        var entrada = new ProfissionalSaudeRequest();
        entrada.setTipo("cirurgiao");
        entrada.setNome("Cirurgião " + id);
        entrada.setRegistroProfissional("CRM " + id);
        entrada.setEspecialidade("Geral");
        entrada.setTelefone("31999999999");
        entrada.setEmail("cirurgiao@exemplo.com");
        var cirurgiao = (Cirurgiao) profissionais.cadastrar(entrada);

        ProcedimentoCirurgico procedimento =
                new ProcedimentoCirurgico(
                        id,
                        pacientes.obter(paciente.id()),
                        cirurgiao,
                        "Cirurgia de teste",
                        "Geral",
                        null,
                        null,
                        inicio,
                        null,
                        null,
                        sala,
                        fim
                );

        return procedimento;
    }

    @Test
    void deveReservarSalaDisponivel() {

        LocalDateTime inicio = LocalDateTime.of(2026, 12, 10, 8, 0);
        LocalDateTime fim = LocalDateTime.of(2026, 12, 10, 10, 0);

        ProcedimentoCirurgico procedimento =
                criarProcedimento(1, sala1, inicio, fim);

        ProcedimentoCirurgico resultado =
                service.reservarSala(procedimento);

        assertNotNull(resultado);
        assertEquals(sala1.getId(),
                resultado.getSalaCirurgica().getId());
    }

    @Test
    void naoDeveReservarMesmaSalaEmHorarioConflitante() {

        LocalDateTime inicio1 = LocalDateTime.of(2026, 12, 10, 8, 0);
        LocalDateTime fim1 = LocalDateTime.of(2026, 12, 10, 10, 0);

        LocalDateTime inicio2 = LocalDateTime.of(2026, 12, 10, 9, 0);
        LocalDateTime fim2 = LocalDateTime.of(2026, 12, 10, 11, 0);

        service.reservarSala(
                criarProcedimento(1, sala1, inicio1, fim1));

        ProcedimentoCirurgico segundo =
                criarProcedimento(2, sala1, inicio2, fim2);

        assertThrows(
                ResponseStatusException.class,
                () -> service.reservarSala(segundo)
        );
    }

    @Test
    void devePermitirReservaEmHorarioPosterior() {

        LocalDateTime inicio1 = LocalDateTime.of(2026, 12, 10, 8, 0);
        LocalDateTime fim1 = LocalDateTime.of(2026, 12, 10, 10, 0);

        LocalDateTime inicio2 = LocalDateTime.of(2026, 12, 10, 10, 0);
        LocalDateTime fim2 = LocalDateTime.of(2026, 12, 10, 12, 0);

        service.reservarSala(
                criarProcedimento(1, sala1, inicio1, fim1));

        ProcedimentoCirurgico segundo =
                criarProcedimento(2, sala1, inicio2, fim2);

        assertDoesNotThrow(
                () -> service.reservarSala(segundo)
        );
    }

    @Test
    void devePermitirMesmoHorarioEmSalasDiferentes() {

        LocalDateTime inicio = LocalDateTime.of(2026, 12, 10, 8, 0);
        LocalDateTime fim = LocalDateTime.of(2026, 12, 10, 10, 0);

        service.reservarSala(
                criarProcedimento(1, sala1, inicio, fim));

        ProcedimentoCirurgico segundo =
                criarProcedimento(2, sala2, inicio, fim);

        assertDoesNotThrow(
                () -> service.reservarSala(segundo)
        );
    }

    @Test
    void devePermitirReservaQuandoProcedimentoAnteriorFoiCancelado() {

        LocalDateTime inicio = LocalDateTime.of(2026, 12, 10, 8, 0);
        LocalDateTime fim = LocalDateTime.of(2026, 12, 10, 10, 0);

        ProcedimentoCirurgico primeiro =
                criarProcedimento(1, sala1, inicio, fim);

        service.reservarSala(primeiro);

        service.cancelarProcedimento(primeiro.getId());

        ProcedimentoCirurgico segundo =
                criarProcedimento(2, sala1, inicio, fim);

        assertDoesNotThrow(
                () -> service.reservarSala(segundo)
        );
    }
}
