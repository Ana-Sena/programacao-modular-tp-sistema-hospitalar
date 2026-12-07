package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.hospital.HospitalErros;
import com.example.TrabalhoSH.api.consulta.ConsultaErros;
import com.example.TrabalhoSH.controller.ProfissionalSaudeController;
import com.example.TrabalhoSH.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProfissionalApiTest extends AgendaTesteBase {
    private MockMvc mvc;

    @BeforeEach
    void prepararHttp() {
        mvc = MockMvcBuilders.standaloneSetup(new ProfissionalSaudeController(new ProfissionalSaudeService(jdbc)))
                .setControllerAdvice(new HospitalErros(), new ConsultaErros()).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"clinicoGeral", "especialista", "cirurgiao"})
    void cadastroEListagemPreservamCategoriaECampos(String categoria) throws Exception {
        String entrada = """
                {"tipo":"%s","nome":"Maria","registroProfissional":"Registro livre",
                 "especialidade":"Cardiologia","telefone":"123","email":"contato"}
                """.formatted(categoria);
        mvc.perform(post("/profissionais").contentType(MediaType.APPLICATION_JSON).content(entrada))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.registroProfissional").value("Registro livre"))
                .andExpect(jsonPath("$.tipo").value(categoria));
        mvc.perform(get("/profissionais")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[2].nome").value("Maria"))
                .andExpect(jsonPath("$[2].tipo").value(categoria))
                .andExpect(jsonPath("$[2].especialidade").value("Cardiologia"))
                .andExpect(jsonPath("$[2].telefone").value("123"))
                .andExpect(jsonPath("$[2].email").value("contato"));
        var recuperado = new ProfissionalSaudeService(jdbc).listar().get(2);
        Class<? extends ProfissionalSaude> classe = switch (categoria) {
            case "clinicoGeral" -> ClinicoGeral.class;
            case "especialista" -> Especialista.class;
            default -> Cirurgiao.class;
        };
        assertInstanceOf(classe, recuperado);
        // Não há requisito de unicidade do registro profissional.
        mvc.perform(post("/profissionais").contentType(MediaType.APPLICATION_JSON).content(entrada))
                .andExpect(status().isCreated());
        assertEquals(4, new ProfissionalSaudeService(jdbc).listar().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "{\"tipo\":\"outro\"}",
            "{\"tipo\":\"cirurgiao\",\"nome\":\"Maria\",\"registroProfissional\":\"CRM\"}",
            "{\"tipo\":\"especialista\",\"nome\":\"Maria\",\"registroProfissional\":\"CRM\",\"especialidade\":\" \"}",
            "{\"tipo\":\"clinicoGeral\",\"registroProfissional\":\"CRM\"}",
            "{\"tipo\":\"clinicoGeral\",\"nome\":\"Maria\",\"registroProfissional\":\" \"}",
            "{\"tipo\":\" \",\"nome\":\"Maria\",\"registroProfissional\":\"CRM\"}"})
    void rejeitaDadosInvalidosComJsonPadronizado(String entrada) throws Exception {
        mvc.perform(post("/profissionais").contentType(MediaType.APPLICATION_JSON).content(entrada))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").isNotEmpty())
                .andExpect(jsonPath("$.trace").doesNotExist());
        assertEquals(2, new ProfissionalSaudeService(jdbc).listar().size());
    }

    @Test
    void clinicoNaoExigeEspecialidadeOuContato() throws Exception {
        mvc.perform(post("/profissionais").contentType(MediaType.APPLICATION_JSON).content("""
                {"tipo":"clinicoGeral","nome":"Maria","registroProfissional":"CRM"}
                """)).andExpect(status().isCreated());
        var profissional = new ProfissionalSaudeService(jdbc).listar().get(2);
        assertNull(profissional.getEspecialidade());
        assertNull(profissional.getTelefone());
        assertNull(profissional.getEmail());
    }

    @Test
    void falhaDoBancoNaoExpoeSqlNaResposta() throws Exception {
        // Restrição exclusiva deste banco em memória, para exercitar o handler real.
        jdbc.execute("ALTER TABLE profissionais ADD CONSTRAINT falha_teste CHECK (nome <> 'Falha')");
        mvc.perform(post("/profissionais").contentType(MediaType.APPLICATION_JSON).content("""
                {"tipo":"clinicoGeral","nome":"Falha","registroProfissional":"CRM"}
                """))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("{\"mensagem\":\"Não foi possível concluir a operação no banco de dados.\"}"));
        assertEquals(2, new ProfissionalSaudeService(jdbc).listar().size());
    }
}
