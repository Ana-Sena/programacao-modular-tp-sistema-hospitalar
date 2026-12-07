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
class IndicadoresAtendimentoTest {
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
    void contaConcluidasNosLimitesENoInteriorExcluindoDemaisRegistros() {
        registrar("ROTINA", "2026-12-01", "CONCLUIDA");
        registrar("ESPECIALIZADA", "2026-12-31", "CONCLUIDA");
        registrar("ROTINA", "2026-12-15", "CONCLUIDA");
        registrar("ROTINA", "2026-11-30", "CONCLUIDA");
        registrar("ROTINA", "2027-01-01", "CONCLUIDA");
        registrar("EMERGENCIA", "2026-12-10", "CONCLUIDA");
        registrar("ROTINA", "2026-12-11", "AGENDADA");
        registrar("ROTINA", "2026-12-12", "CONFIRMADA");
        registrar("ROTINA", "2026-12-13", "EM_ATENDIMENTO");
        registrar("ROTINA", "2026-12-14", "CANCELADA");
        registrar("ROTINA", "2026-12-16", "NAO_COMPARECEU");
        var antes = service.listar();
        var inicio = LocalDate.of(2026, 12, 1);
        var fim = LocalDate.of(2026, 12, 31);
        assertEquals(new ConsultasRealizadasResposta(inicio, fim, 3), service.contarRealizadas(inicio, fim));
        assertEquals(1, service.contarRealizadas(inicio, inicio).quantidade());
        assertEquals(0, service.contarRealizadas(data, data).quantidade());
        assertEquals(antes, service.listar());
    }

    @Test
    void contaModalidadesComZerosETodasSituacoesOuFiltro() {
        registrar("ROTINA", "2026-12-01", "CANCELADA");
        registrar("ROTINA", "2026-12-02", "NAO_COMPARECEU");
        registrar("ROTINA", "2026-12-03", "CONCLUIDA");
        registrar("EMERGENCIA", "2026-12-04", "CONCLUIDA");
        var antes = service.listar();
        assertEquals(quantidades(3, 0, 1), service.contarPorModalidade(null));
        assertEquals(quantidades(1, 0, 1), service.contarPorModalidade("CONCLUIDA"));
        assertEquals(quantidades(1, 0, 0), service.contarPorModalidade("CANCELADA"));
        assertEquals(quantidades(0, 0, 0), service.contarPorModalidade("CONFIRMADA"));
        assertEquals(antes, service.listar());
        registrar("ESPECIALIZADA", "2026-12-05", "AGENDADA");
        assertEquals(quantidades(3, 1, 1), service.contarPorModalidade(null));
    }

    @Test
    void armazenamentoVazioRetornaZerosEValidaParametros() {
        assertEquals(0, service.contarRealizadas(data, data).quantidade());
        assertEquals(quantidades(0, 0, 0), service.contarPorModalidade(null));
        assertThrows(IllegalArgumentException.class, () -> service.contarRealizadas(null, data));
        assertThrows(IllegalArgumentException.class, () -> service.contarRealizadas(data, null));
        assertThrows(IllegalArgumentException.class, () -> service.contarRealizadas(data.plusDays(1), data));
        assertThrows(IllegalArgumentException.class, () -> service.contarPorModalidade("DESCONHECIDA"));
    }

    private java.util.List<QuantidadeModalidadeResposta> quantidades(long rotina, long especializada, long emergencia) {
        return java.util.List.of(new QuantidadeModalidadeResposta(ModalidadeConsulta.ROTINA, rotina),
                new QuantidadeModalidadeResposta(ModalidadeConsulta.ESPECIALIZADA, especializada),
                new QuantidadeModalidadeResposta(ModalidadeConsulta.EMERGENCIA, emergencia));
    }

    private void registrar(String modalidade, String dia, String situacao) {
        LocalDate dataConsulta = LocalDate.parse(dia);
        boolean emergencia = modalidade.equals("EMERGENCIA");
        var resposta = service.cadastrar(new CadastroConsulta(modalidade, dataConsulta,
                java.time.LocalTime.of(10, 0), p1, m1, "Retorno", null,
                "Cardiologia", emergencia ? "ALTA" : null, emergencia ? null : dataConsulta.atTime(11, 0)));
        if (situacao.equals("CANCELADA") || situacao.equals("NAO_COMPARECEU")) {
            service.alterarSituacao(resposta.id(), new AlteracaoSituacao(situacao));
            return;
        }
        if (situacao.equals("AGENDADA"))
            return;
        if (!emergencia)
            service.alterarSituacao(resposta.id(), new AlteracaoSituacao("CONFIRMADA"));
        if (situacao.equals("CONFIRMADA"))
            return;
        service.alterarSituacao(resposta.id(), new AlteracaoSituacao("EM_ATENDIMENTO"));
        if (situacao.equals("CONCLUIDA")) {
            service.alterarSituacao(resposta.id(), new AlteracaoSituacao("CONCLUIDA"));
        }
    }

    @AfterEach
    void encerrar() {
        if (banco != null) {
            banco.shutdown();
        }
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
