package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.cirurgia.*;
import com.example.TrabalhoSH.api.consulta.ConsultaController;
import com.example.TrabalhoSH.api.consulta.ConsultaErros;
import com.example.TrabalhoSH.api.hospital.HospitalErros;
import com.example.TrabalhoSH.controller.ProfissionalSaudeController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** HTTP sem servidor; serviços reais usam transações e conexões do H2 exclusivo de cada teste. */
class CirurgiaApiTest extends AgendaTesteBase {
    private MockMvc mvc;
    private static final String ROTA = "/procedimentos-cirurgicos";

    @BeforeEach
    void prepararHttp() {
        mvc = MockMvcBuilders.standaloneSetup(new ProcedimentoCirurgicoController(cirurgias()),
                new SalaCirurgicaController(cirurgias()), new ConsultaController(consultas()),
                new ProfissionalSaudeController(new ProfissionalSaudeService(jdbc)))
                .setControllerAdvice(new HospitalErros(), new ConsultaErros()).build();
    }

    @Test
    void cadastraListaSalasERejeitaDuplicidadeSemAlterarOriginal() throws Exception {
        String json = "{\"id\":\"s3\",\"numero\":\"Subsolo\",\"andar\":-1}";
        mvc.perform(post("/salas-cirurgicas").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value("s3"))
                .andExpect(jsonPath("$.andar").value(-1));
        mvc.perform(get("/salas-cirurgicas")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        mvc.perform(post("/salas-cirurgicas").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        assertEquals(3, cirurgias().listarSalas().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"id\":\"s3\",\"numero\":\"103\"}",
            "{\"id\":\" \",\"numero\":\"103\",\"andar\":1}",
            "{\"id\":\"s3\",\"numero\":\" \",\"andar\":1}", "{"})
    void rejeitaSalaInvalida(String json) throws Exception {
        mvc.perform(post("/salas-cirurgicas").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        assertEquals(2, cirurgias().listarSalas().size());
    }

    @Test
    void cadastraRecuperaEConcluiPelasRegrasDeDominio() throws Exception {
        cadastrar(json(1, p1, m1, "s1")).andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost" + ROTA + "/1"))
                .andExpect(jsonPath("$.situacao").value("AGENDADO"))
                .andExpect(jsonPath("$.dataHoraInicio").isEmpty()).andExpect(jsonPath("$.dataHoraFim").isEmpty())
                .andExpect(jsonPath("$.pacienteId").value(p1)).andExpect(jsonPath("$.cirurgiaoId").value(m1));
        mvc.perform(get(ROTA + "/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Procedimento de teste"))
                .andExpect(jsonPath("$.tipo").value("Texto livre"))
                .andExpect(jsonPath("$.observacoesPreOperatorias").value("Jejum"));
        mvc.perform(get(ROTA)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        situacao(1, "CONCLUIDO").andExpect(status().isConflict());
        situacao(1, "EM_ANDAMENTO").andExpect(status().isOk())
                .andExpect(jsonPath("$.dataHoraInicio").isNotEmpty());
        situacao(1, "EM_ANDAMENTO").andExpect(status().isConflict());
        situacao(1, "CONCLUIDO").andExpect(status().isOk())
                .andExpect(jsonPath("$.dataHoraFim").isNotEmpty());
        situacao(1, "CANCELADO").andExpect(status().isConflict());
        situacao(1, "CONCLUIDO").andExpect(status().isConflict());
        assertEquals("CONCLUIDO", cirurgias().obterProcedimento(1).getSituacao().name());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void cancelaAgendadoOuEmAndamentoELiberaReserva(boolean iniciar) throws Exception {
        cadastrar(json(1, p1, m1, "s1")).andExpect(status().isCreated());
        if (iniciar) situacao(1, "EM_ANDAMENTO").andExpect(status().isOk());
        situacao(1, "CANCELADO").andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("CANCELADO"));
        for (String destino : new String[]{"EM_ANDAMENTO", "CONCLUIDO", "CANCELADO", "AGENDADO"}) {
            situacao(1, destino).andExpect(status().isConflict()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        }
        cadastrar(json(2, p1, m1, "s1")).andExpect(status().isCreated());
        assertEquals("CANCELADO", cirurgias().obterProcedimento(1).getSituacao().name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "pacienteId", "cirurgiaoId", "salaId", "descricao", "tipo", "dataHoraPrevista", "dataHoraFimPrevista"})
    void camposObrigatoriosAusentesNaoGravam(String campo) throws Exception {
        String entrada = json(1, p1, m1, "s1").replaceAll("\"" + campo + "\"\\s*:\\s*(\"[^\"]*\"|1),?", "")
                .replaceAll(",\\s*}", "}");
        cadastrar(entrada).andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        assertEquals(0, totalRegistros());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"situacao\":\"CONCLUIDO\"", "\"dataHoraInicio\":\"2026-12-10T08:00:00\"",
            "\"dataHoraFim\":\"2026-12-10T10:00:00\"", "\"paciente\":{\"id\":\"falso\"}",
            "\"cirurgiao\":{\"id\":\"falso\",\"especialidade\":\"Cardiologia\"}"})
    void rejeitaEstadoDatasEObjetosImpostosNoJson(String extra) throws Exception {
        cadastrar(json(1, p1, m1, "s1").replace("}", "," + extra + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        assertEquals(0, totalRegistros());
    }

    @Test
    void intervalosIdsTiposEJsonInvalidosRetornam400() throws Exception {
        String valido = json(1, p1, m1, "s1");
        for (String invalido : new String[]{"{", "{}", valido.replace("10:00:00", "08:00:00"),
                valido.replace("10:00:00", "07:00:00"), valido.replace("\"id\":1", "\"id\":0"),
                valido.replace("\"id\":1", "\"id\":2147483648"),
                valido.replace("Procedimento de teste", " "), valido.replace("Texto livre", " "),
                valido.replace("2026-12-10T08:00:00", "não é data")}) {
            cadastrar(invalido).andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        }
        for (String id : new String[]{"abc", "0", "-1", "2147483648"}) {
            mvc.perform(get(ROTA + "/" + id)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.mensagem").isNotEmpty());
        }
        assertEquals(0, totalRegistros());
    }

    @Test
    void registrosInexistentesRetornam404() throws Exception {
        for (String entrada : new String[]{json(1, "ausente", m1, "s1"), json(1, p1, "ausente", "s1"),
                json(1, p1, m1, "ausente")}) {
            cadastrar(entrada).andExpect(status().isNotFound()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        }
        mvc.perform(get(ROTA + "/999")).andExpect(status().isNotFound());
        for (String destino : new String[]{"EM_ANDAMENTO", "CONCLUIDO", "CANCELADO"}) {
            situacao(999, destino).andExpect(status().isNotFound());
        }
        assertEquals(0, totalRegistros());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SALA", "PACIENTE", "PROFISSIONAL", "ID"})
    void conflitosRetornam409SemAlteracaoParcial(String recurso) throws Exception {
        cadastrar(json(1, p1, m1, "s1")).andExpect(status().isCreated());
        cadastrar(json(recurso.equals("ID") ? 1 : 2, recurso.equals("PACIENTE") ? p1 : p2,
                recurso.equals("PROFISSIONAL") ? m1 : m2, recurso.equals("SALA") ? "s1" : "s2"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        assertEquals(1, totalRegistros());
        assertEquals("AGENDADO", cirurgias().obterProcedimento(1).getSituacao().name());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void conflitosCruzadosRetornam409NosDoisSentidos(boolean consultaPrimeiro) throws Exception {
        String consulta = """
                {"modalidade":"ROTINA","data":"2026-12-10","horario":"08:00:00",
                 "dataHoraFim":"2026-12-10T10:00:00","pacienteId":"%s",
                 "medicoResponsavelId":"%s","motivo":"Retorno"}
                """.formatted(p1, m1);
        if (consultaPrimeiro) {
            mvc.perform(post("/consultas").contentType(MediaType.APPLICATION_JSON).content(consulta))
                    .andExpect(status().isCreated());
            cadastrar(json(1, p1, m1, "s1")).andExpect(status().isConflict());
        } else {
            cadastrar(json(1, p1, m1, "s1")).andExpect(status().isCreated());
            mvc.perform(post("/consultas").contentType(MediaType.APPLICATION_JSON).content(consulta))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        }
        assertEquals(1, totalRegistros());
    }

    @Test
    void alteracaoRejeitaCamposExtrasESituacaoDesconhecida() throws Exception {
        cadastrar(json(1, p1, m1, "s1")).andExpect(status().isCreated());
        for (String entrada : new String[]{"{}", "{", "{\"situacao\":\"OUTRA\"}",
                "{\"situacao\":\"EM_ANDAMENTO\",\"dataHoraInicio\":\"2026-12-10T07:00:00\"}"}) {
            mvc.perform(patch(ROTA + "/1/situacao").contentType(MediaType.APPLICATION_JSON).content(entrada))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty());
        }
        assertEquals("AGENDADO", cirurgias().obterProcedimento(1).getSituacao().name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"clinicoGeral", "especialista"})
    void profissionalCadastradoSemHabilitacaoNaoOpera(String categoria) throws Exception {
        mvc.perform(post("/profissionais").contentType(MediaType.APPLICATION_JSON).content("""
                {"tipo":"%s","nome":"Maria","registroProfissional":"CRM 123","especialidade":"Cardiologia"}
                """.formatted(categoria))).andExpect(status().isCreated());
        var profissional = new ProfissionalSaudeService(jdbc).listar().get(2);
        cadastrar(json(1, p1, profissional.getId(), "s1")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Somente cirurgiões podem realizar procedimentos cirúrgicos."));
        assertEquals(0, totalRegistros());
    }

    private ResultActions cadastrar(String entrada) throws Exception {
        return mvc.perform(post(ROTA).contentType(MediaType.APPLICATION_JSON).content(entrada));
    }

    private ResultActions situacao(int id, String destino) throws Exception {
        return mvc.perform(patch(ROTA + "/{id}/situacao", id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"situacao\":\"" + destino + "\"}"));
    }

    private String json(int id, String paciente, String medico, String sala) {
        return """
                {"id":%d,"pacienteId":"%s","cirurgiaoId":"%s","salaId":"%s",
                 "descricao":"Procedimento de teste","tipo":"Texto livre","observacoesPreOperatorias":"Jejum",
                 "dataHoraPrevista":"2026-12-10T08:00:00","dataHoraFimPrevista":"2026-12-10T10:00:00"}
                """.formatted(id, paciente, medico, sala);
    }
}
