package com.example.TrabalhoSH.util;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** Operação independente de domínio, Spring e armazenamento. */
public final class ConsultaColecoes {
    private ConsultaColecoes() { }

    public static <T> List<T> filtrarEOrdenar(Collection<T> origem,
            Predicate<? super T> criterio, Comparator<? super T> ordem) {
        // O stream ordena o resultado, sem remover ou reposicionar elementos da origem.
        return origem.stream().filter(criterio).sorted(ordem).toList();
    }
}
