package com.example.TrabalhoSH.api.consulta;

import com.example.TrabalhoSH.api.paciente.*;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.paciente.Endereco;
import com.example.TrabalhoSH.service.ProfissionalSaudeService;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.junit.jupiter.api.AfterEach;

/** Serviços reais em memória; sem servidor ou contexto Spring. */
class FiltrosAtendimentoTest {
    private ConsultaService service;
    private EmbeddedDatabase banco;
    private String p1, p2, m1, m2;
    private final LocalDate data = LocalDate.of(2026, 12, 7);

    @BeforeEach
    void preparar() {

        banco = new EmbeddedDatabaseBuilder()
                .generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2)
                .addScript("schema.sql")
                .build();

        var jdbc = new JdbcTemplate(banco);
        var pacientes = new PacienteService(jdbc);

        var profissionais = new ProfissionalSaudeService(jdbc);

        p1 = paciente(pacientes, "52998224725");
        p2 = paciente(pacientes, "11144477735");
        m1 = medico(profissionais, "CRM 1");
        m2 = medico(profissionais, "CRM 2");
        service = new ConsultaService(pacientes, profissionais, jdbc);
    }

    @Test
    void filtrosIndividuaisCombinadosESemResultados() {
        var primeira = emergencia("ALTA", 7, 10, p1, m1);
        var segunda = emergencia("BAIXA", 7, 11, p1, m2);
        var terceira = emergencia("MODERADA", 7, 12, p2, m1);
        var confirmada = service.alterarSituacao(primeira.id(), new AlteracaoSituacao("EM_ATENDIMENTO"));
        assertEquals(java.util.List.of(confirmada, segunda, terceira), service.listar());
        assertEquals(service.listar(), service.listar(null, null, null));
        assertEquals(java.util.List.of(confirmada, segunda), service.listar(p1, null, null));
        assertEquals(java.util.List.of(confirmada, terceira), service.listar(null, m1, null));
        assertEquals(java.util.List.of(confirmada), service.listar(null, null, "EM_ATENDIMENTO"));
        assertEquals(java.util.List.of(confirmada), service.listar(p1, m1, "EM_ATENDIMENTO"));
        assertTrue(service.listar(p1, m2, "EM_ATENDIMENTO").isEmpty());
        assertTrue(service.listar("inexistente", null, null).isEmpty());
        assertTrue(service.listar(null, "999", null).isEmpty());
        assertTrue(service.listar(null, null, "CANCELADA").isEmpty());
        assertEquals(java.util.List.of(confirmada), service.listarEmergencias(p1, m1, "EM_ATENDIMENTO"));
        assertTrue(service.listarEmergencias(null, null, "AGENDADA").isEmpty());
    }

    @Test
    void ordenaPrioridadesDataHorarioEIdSemIncluirRotinaOuModificarOrigem() {
        var baixa = emergencia("BAIXA", 7, 8, p1, m1);
        var alta = emergencia("ALTA", 7, 8, p1, m1);
        var moderada = emergencia("MODERADA", 7, 8, p1, m1);
        var criticaRecente = emergencia("CRITICA", 8, 7, p1, m1);
        var criticaTarde = emergencia("CRITICA", 7, 12, p1, m1);
        var empate1 = emergencia("CRITICA", 7, 9, p1, m1);
        var empate2 = emergencia("CRITICA", 7, 9, p1, m1);
        service.cadastrar(new CadastroConsulta("ROTINA", data, data.atTime(10, 0).toLocalTime(),
                p1, m1, "Retorno", null, null, null, data.atTime(11, 0)));
        var antes = service.listar();
        var empates = java.util.stream.Stream.of(empate1, empate2)
                .sorted(java.util.Comparator.comparing(ConsultaResposta::id)).toList();
        assertEquals(java.util.List.of(empates.get(0), empates.get(1), criticaTarde,
                criticaRecente, alta, moderada, baixa), service.listarEmergencias(null, null, null));
        service.listar(p1, m1, "AGUARDANDO_AVALIACAO");
        assertEquals(antes, service.listar());
    }

    @Test
    void listaVaziaSemRegistros() {
        assertTrue(service.listar().isEmpty());
        assertTrue(service.listarEmergencias(null, null, null).isEmpty());
    }

    @Test
    void rejeitaParametrosInvalidosMesmoSemRegistros() {
        for (String id : new String[] { "0", "-1", "", "   " }) {
            assertThrows(IllegalArgumentException.class, () -> service.listar(id, null, null));
            assertThrows(IllegalArgumentException.class, () -> service.listar(null, id, null));
        }
        for (String situacao : new String[] { "", "DESCONHECIDA", "agendada" }) {
            assertThrows(IllegalArgumentException.class, () -> service.listar(null, null, situacao));
        }
    }

    @AfterEach
    void encerrar() {
        if (banco != null) {
            banco.shutdown();
        }
    }

    private ConsultaResposta emergencia(String prioridade, int dia, int hora, String paciente, String medico) {
        return service.cadastrar(new CadastroConsulta("EMERGENCIA", data.withDayOfMonth(dia),
                data.atTime(hora, 0).toLocalTime(), paciente, medico, null, null, null, prioridade, null));
    }

    private String paciente(PacienteService pacientes, String cpf) {
        return pacientes.cadastrar(new CadastroPaciente("Ana", cpf, LocalDate.of(2000, 1, 1),
                "31999999999", "ana@exemplo.com", new Endereco("Rua A", "10", null,
                        "Centro", "Belo Horizonte", "MG", "30100000")))
                .id();
    }

    private String medico(ProfissionalSaudeService profissionais, String registro) {
        var entrada = new ProfissionalSaudeRequest();
        entrada.setTipo("especialista");
        entrada.setNome("Helena");
        entrada.setRegistroProfissional(registro);
        entrada.setEspecialidade("Cardiologia");
        return profissionais.cadastrar(entrada).getId();
    }
}
