package com.example.TrabalhoSH.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConsultaColecoesTest {
    @Test
    void contaEAgrupaUsandoComportamentosRecebidosSemModificarOrigem() {
        var origem = new ArrayList<>(List.of("Ana", "Alexia", "Evelyn", "Ana"));
        Predicate<String> nomeComA = nome -> nome.startsWith("A");
        java.util.function.Function<String, Integer> tamanho = String::length;
        assertEquals(3, ConsultaColecoes.contar(origem, nomeComA));
        assertEquals(java.util.Map.of(3, 2L, 6, 1L),
                ConsultaColecoes.contarPorGrupo(origem, nomeComA, tamanho));
        assertEquals(List.of("Ana", "Alexia", "Evelyn", "Ana"), origem);
    }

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
