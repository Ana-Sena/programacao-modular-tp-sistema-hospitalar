package com.example.TrabalhoSH.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConsultaColecoesTest {
    @Test
    void combinaPredicadosEOrdenaSemModificarColecaoOriginal() {
        var origem = new ArrayList<>(List.of(4, 1, 3, 2));
        Predicate<Integer> positivo = numero -> numero > 0;
        Predicate<Integer> par = numero -> numero % 2 == 0;
        assertEquals(List.of(2, 4), ConsultaColecoes.filtrarEOrdenar(
                origem, positivo.and(par), Comparator.naturalOrder()));
        assertEquals(List.of(4, 1, 3, 2), origem);
        assertTrue(ConsultaColecoes.filtrarEOrdenar(origem,
                numero -> numero < 0, Comparator.naturalOrder()).isEmpty());
    }
}
