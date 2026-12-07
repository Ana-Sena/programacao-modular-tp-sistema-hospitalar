
package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.model.ProcedimentoCirurgico;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ProcedimentoCirurgicoServiceTest {

    private ProcedimentoCirurgicoService service;
    private SalaCirurgica sala1;
    private SalaCirurgica sala2;

    @BeforeEach
    void configurar() {
        service = new ProcedimentoCirurgicoService();

        sala1 = new SalaCirurgica("1", "101", 1);
        sala2 = new SalaCirurgica("2", "102", 1);

        service.cadastrarSala(sala1);
        service.cadastrarSala(sala2);
    }

    private ProcedimentoCirurgico criarProcedimento(
            int id,
            SalaCirurgica sala,
            LocalDateTime inicio,
            LocalDateTime fim) {

        ProcedimentoCirurgico procedimento =
                new ProcedimentoCirurgico(
                        id,
                        null,
                        null,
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

        primeiro.cancelarProcedimento();

        ProcedimentoCirurgico segundo =
                criarProcedimento(2, sala1, inicio, fim);

        assertDoesNotThrow(
                () -> service.reservarSala(segundo)
        );
    }
}
