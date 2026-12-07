
package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import com.example.TrabalhoSH.model.ProcedimentoCirurgico;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProcedimentoCirurgicoService {

    private final Map<String, SalaCirurgica> salas = new LinkedHashMap<>();

    private final Map<Integer, ProcedimentoCirurgico> procedimentos =
            new LinkedHashMap<>();

    /**
     * Cadastra uma sala cirúrgica.
     */
    public synchronized SalaCirurgica cadastrarSala(
            SalaCirurgica sala) {

        if (sala == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A sala cirúrgica é obrigatória."
            );
        }

        if (salas.containsKey(sala.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Já existe uma sala com esse identificador."
            );
        }

        salas.put(sala.getId(), sala);

        return sala;
    }

    /**
     * Lista as salas cirúrgicas cadastradas.
     */
    public synchronized List<SalaCirurgica> listarSalas() {
        return List.copyOf(salas.values());
    }

    /**
     * Lista os procedimentos cirúrgicos cadastrados.
     */
    public synchronized List<ProcedimentoCirurgico> listarProcedimentos() {
        return List.copyOf(procedimentos.values());
    }

    /**
     * Reserva uma sala para um procedimento cirúrgico.
     */
    public synchronized ProcedimentoCirurgico reservarSala(
            ProcedimentoCirurgico procedimento) {

        if (procedimento == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O procedimento cirúrgico é obrigatório."
            );
        }

        SalaCirurgica salaSolicitada = procedimento.getSalaCirurgica();

        if (salaSolicitada == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "É necessário informar uma sala cirúrgica."
            );
        }

        SalaCirurgica salaCadastrada = salas.get(salaSolicitada.getId());

        if (salaCadastrada == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Sala cirúrgica não encontrada."
            );
        }

        LocalDateTime inicio = procedimento.getDataHoraPrevista();
        LocalDateTime fim = procedimento.getDataHoraFimPrevista();

        if (inicio == null || fim == null || !inicio.isBefore(fim)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Os horários do procedimento são inválidos."
            );
        }

        if (procedimentos.containsKey(procedimento.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Já existe um procedimento com esse identificador."
            );
        }

        if (existeConflito(salaCadastrada, inicio, fim)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A sala cirúrgica já está reservada nesse horário."
            );
        }

        procedimento.setSalaCirurgica(salaCadastrada);

        procedimentos.put(procedimento.getId(), procedimento);

        return procedimento;
    }

    /**
     * Verifica se existe outro procedimento no mesmo horário e sala.
     */
    private boolean existeConflito(
            SalaCirurgica sala,
            LocalDateTime novoInicio,
            LocalDateTime novoFim) {

        return procedimentos.values().stream().anyMatch(existente -> {

            if (existente.getSituacao() == SituacaoProcedimento.CANCELADO) {
                return false;
            }

            if (!existente.getSalaCirurgica().getId()
                    .equals(sala.getId())) {
                return false;
            }

            LocalDateTime inicioExistente =
                    existente.getDataHoraPrevista();

            LocalDateTime fimExistente =
                    existente.getDataHoraFimPrevista();

            return novoInicio.isBefore(fimExistente)
                    && novoFim.isAfter(inicioExistente);
        });
    }
}