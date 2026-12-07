
package com.example.TrabalhoSH.dominio.cirurgia;

public class SalaCirurgica {

    private final String id;
    private final String numero;
    private final int andar;

    public SalaCirurgica(String id, String numero, int andar) {

        if (id == null || id.isBlank()
                || numero == null || numero.isBlank()) {
            throw new IllegalArgumentException(
                    "Identificador e número da sala são obrigatórios.");
        }

        this.id = id.strip();
        this.numero = numero.strip();
        this.andar = andar;
    }

    public String getId() {
        return id;
    }

    public String getNumero() {
        return numero;
    }

    public int getAndar() {
        return andar;
    }
}
