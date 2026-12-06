package com.example.TrabalhoSH.util;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.function.Predicate;

/** Operação independente de domínio, Spring e armazenamento. */
public final class ConsultaColecoes {
    private ConsultaColecoes() { }

    public static <T> List<T> filtrarEOrdenar(Collection<T> origem,
            Predicate<? super T> criterio, Comparator<? super T> ordem) {
        // O stream ordena o resultado, sem remover ou reposicionar elementos da origem.
        return origem.stream().filter(criterio).sorted(ordem).toList();
    }

    public static <T> long contar(Collection<T> origem, Predicate<? super T> criterio) {
        return origem.stream().filter(criterio).count();
    }

    public static <T, K> Map<K, Long> contarPorGrupo(Collection<T> origem,
            Predicate<? super T> criterio, Function<? super T, ? extends K> agrupamento) {
        // Predicate seleciona os registros; Function define a chave de cada grupo.
        return origem.stream().filter(criterio)
                .collect(Collectors.groupingBy(agrupamento, Collectors.counting()));
    }
}
