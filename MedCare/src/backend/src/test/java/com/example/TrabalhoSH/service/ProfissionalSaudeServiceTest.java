
package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.exception.ProfissionalIncompativelException;
import com.example.TrabalhoSH.model.Cirurgiao;
import com.example.TrabalhoSH.model.ClinicoGeral;
import com.example.TrabalhoSH.model.Especialista;
import com.example.TrabalhoSH.model.ProfissionalSaude;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class ProfissionalSaudeServiceTest {

    private ProfissionalSaudeService service;
    private EmbeddedDatabase banco;
    private Especialista especialista;
    private Cirurgiao cirurgiao;
    private ClinicoGeral clinicoGeral;

    @BeforeEach
    void configurar() {
        banco = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).addScript("schema.sql").build();
        service = new ProfissionalSaudeService(new JdbcTemplate(banco));

        especialista = new Especialista(
                "Ana",
                "CRM123",
                "Cardiologia",
                "31999999999",
                "ana@email.com"
        );

        cirurgiao = new Cirurgiao(
                "Carlos",
                "CRM456",
                "Cardiologia",
                "31988888888",
                "carlos@email.com"
        );

        clinicoGeral = new ClinicoGeral(
                "Maria",
                "CRM789",
                "31977777777",
                "maria@email.com"
        );
    }

    @AfterEach
    void encerrar() {
        if (banco != null) banco.shutdown();
    }

    @Test
    void deveAceitarEspecialidadeCompativel() {
        assertDoesNotThrow(() ->
                service.validarEspecialidade(
                        especialista,
                        "Cardiologia"
                )
        );
    }

    @Test
    void deveRejeitarEspecialidadeIncompativel() {
        assertThrows(
                ProfissionalIncompativelException.class,
                () -> service.validarEspecialidade(
                        especialista,
                        "Dermatologia"
                )
        );
    }

    @Test
    void deveRejeitarEspecialidadeNaoInformada() {
        assertThrows(
                ProfissionalIncompativelException.class,
                () -> service.validarEspecialidade(
                        especialista,
                        null
                )
        );
    }

    @Test
    void deveAceitarProfissionalCirurgiao() {
        assertDoesNotThrow(() ->
                service.validarHabilitacaoCirurgica(cirurgiao)
        );
    }

    @Test
    void naoDevePermitirCirurgiaComClinicoGeral() {
        assertThrows(
                ProfissionalIncompativelException.class,
                () -> service.validarHabilitacaoCirurgica(clinicoGeral)
        );
    }

    @Test
    void deveRejeitarProfissionalNuloNaValidacaoDeEspecialidade() {
        assertThrows(
                ResponseStatusException.class,
                () -> service.validarEspecialidade(null, "Cardiologia")
        );
    }

    @Test
    void deveRejeitarProfissionalNuloNaValidacaoCirurgica() {
        assertThrows(
                ResponseStatusException.class,
                () -> service.validarHabilitacaoCirurgica(null)
        );
    }
}
