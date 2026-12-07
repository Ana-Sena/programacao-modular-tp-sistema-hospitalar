package com.example.TrabalhoSH.api.consulta;

import com.example.TrabalhoSH.api.paciente.*;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import com.example.TrabalhoSH.dominio.atendimento.AtendimentoIndisponivelException;
import com.example.TrabalhoSH.dominio.paciente.Endereco;
import com.example.TrabalhoSH.service.ProfissionalSaudeService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.junit.jupiter.api.AfterEach;

/** Serviços reais em memória; sem servidor ou contexto Spring. */
class ConflitosAgendamentoTest {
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
    void permiteAgendamentoValidoERecursosDiferentes() {
        var consulta = service.cadastrar(entrada(10, 12, p1, m1));
        assertEquals(data.atTime(12, 0), consulta.dataHoraFim());
        assertEquals(consulta, service.buscar(consulta.id()));
        service.cadastrar(entrada(10, 12, p2, m2));
        assertEquals(2, service.listar().size());
    }

    @ParameterizedTest
    @CsvSource({ "9,11", "11,13", "10,12", "10,11", "9,13" })
    void rejeitaSobreposicaoDoProfissionalEPreservaDados(int inicio, int fim) {
        service.cadastrar(entrada(10, 12, p1, m1));
        var antes = service.listar();
        assertThrows(AtendimentoIndisponivelException.class,
                () -> service.cadastrar(entrada(inicio, fim, p2, m1)));
        assertEquals(antes, service.listar());
    }

    @Test
    void rejeitaMesmoPacienteComProfissionaisDiferentes() {
        service.cadastrar(entrada(10, 12, p1, m1));
        var antes = service.listar();
        var erro = assertThrows(AtendimentoIndisponivelException.class,
                () -> service.cadastrar(entrada(11, 13, p1, m2)));
        assertTrue(erro.getMessage().contains("Paciente"));
        assertEquals(antes, service.listar());
        assertEquals(409, new ConsultaErros().conflito(erro).getStatusCode().value());
    }

    @Test
    void permiteConsecutivosNosDoisLimites() {
        service.cadastrar(entrada(10, 12, p1, m1));
        service.cadastrar(entrada(12, 13, p1, m1));
        service.cadastrar(entrada(9, 10, p1, m1));
        assertEquals(3, service.listar().size());
    }

    @ParameterizedTest
    @ValueSource(strings = { "CANCELADA", "NAO_COMPARECEU" })
    void liberaHorarioMasNaoPermiteReativacao(String situacao) {
        var original = service.cadastrar(entrada(10, 12, p1, m1));
        service.alterarSituacao(original.id(), new AlteracaoSituacao(situacao));
        service.cadastrar(entrada(10, 12, p1, m1));
        var antes = service.listar();
        assertThrows(AtendimentoIndisponivelException.class,
                () -> service.alterarSituacao(original.id(), new AlteracaoSituacao("CONFIRMADA")));
        assertEquals(antes, service.listar());
    }

    @Test
    void mudancasDeSituacaoIgnoramProprioRegistroEMantemBloqueioAteConcluida() {
        var original = service.cadastrar(entrada(10, 12, p1, m1));
        for (String situacao : new String[] { "CONFIRMADA", "EM_ATENDIMENTO", "CONCLUIDA" }) {
            service.alterarSituacao(original.id(), new AlteracaoSituacao(situacao));
            service.alterarSituacao(original.id(), new AlteracaoSituacao(situacao));
            var antes = service.listar();
            assertThrows(AtendimentoIndisponivelException.class,
                    () -> service.cadastrar(entrada(10, 12, p1, m1)));
            assertEquals(antes, service.listar());
        }
    }

    @Test
    void rejeitaFimAusenteIgualOuAnteriorSemSalvar() {
        for (LocalDateTime fim : new LocalDateTime[] { null, data.atTime(10, 0), data.atTime(9, 0) }) {
            var entrada = new CadastroConsulta("ROTINA", data, data.atTime(10, 0).toLocalTime(),
                    p1, m1, "Retorno", null, null, null, fim);
            assertThrows(IllegalArgumentException.class, () -> service.cadastrar(entrada));
            assertTrue(service.listar().isEmpty());
        }
    }

    @Test
    void verificaConflitosEntreRotinaEEspecializadaEAtravessandoMeiaNoite() {
        service.cadastrar(new CadastroConsulta("ESPECIALIZADA", data, data.atTime(23, 0).toLocalTime(),
                p1, m1, null, null, "Cardiologia", null, data.plusDays(1).atTime(1, 0)));
        assertThrows(AtendimentoIndisponivelException.class, () -> service.cadastrar(
                new CadastroConsulta("ROTINA", data.plusDays(1), data.atStartOfDay().toLocalTime(),
                        p2, m1, "Retorno", null, null, null, data.plusDays(1).atTime(2, 0))));
    }

    @Test
    void emergenciaContinuaSemFimOuAgendamentoPrevio() {
        var emergencia = service.cadastrar(new CadastroConsulta("EMERGENCIA", data,
                data.atTime(10, 0).toLocalTime(), p1, m1, null, null, null, "ALTA", null));
        service.cadastrar(entrada(10, 12, p1, m1));
        assertEquals("EM_ATENDIMENTO", service.alterarSituacao(emergencia.id(),
                new AlteracaoSituacao("EM_ATENDIMENTO")).situacao());
        assertNull(service.buscar(emergencia.id()).dataHoraFim());
    }

    @AfterEach
    void encerrar() {
        if (banco != null) {
            banco.shutdown();
        }
    }

    private CadastroConsulta entrada(int inicio, int fim, String paciente, String medico) {
        return new CadastroConsulta("ROTINA", data, data.atTime(inicio, 0).toLocalTime(),
                paciente, medico, "Retorno", null, null, null, data.atTime(fim, 0));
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
