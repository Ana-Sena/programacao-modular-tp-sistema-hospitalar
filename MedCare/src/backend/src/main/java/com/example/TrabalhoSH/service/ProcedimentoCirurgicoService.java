
package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import com.example.TrabalhoSH.model.ProcedimentoCirurgico;
import com.example.TrabalhoSH.api.consulta.ConsultaService;
import com.example.TrabalhoSH.api.paciente.PacienteService;
import com.example.TrabalhoSH.model.Cirurgiao;
import com.example.TrabalhoSH.model.ProfissionalSaude;
import com.example.TrabalhoSH.dominio.paciente.Paciente;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProcedimentoCirurgicoService {

    private final JdbcTemplate jdbc;

    private final Map<Integer, ProcedimentoCirurgico> procedimentos = new LinkedHashMap<>();

    private final ConsultaService consultas;
    private final PacienteService pacientes;
    private final ProfissionalSaudeService profissionais;

    public ProcedimentoCirurgicoService(
            ConsultaService consultas,
            PacienteService pacientes,
            ProfissionalSaudeService profissionais, JdbcTemplate jdbc) {

        this.jdbc = jdbc;

        this.consultas = consultas;
        this.pacientes = pacientes;
        this.profissionais = profissionais;
    }

    /**
     * Cadastra uma sala cirúrgica.
     */
    @Transactional
    public synchronized SalaCirurgica cadastrarSala(
            SalaCirurgica sala) {

        if (sala == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A sala cirúrgica é obrigatória.");
        }

        try {
            jdbc.update("INSERT INTO salas_cirurgicas (id, numero, andar) VALUES (?, ?, ?)",
                    sala.getId(), sala.getNumero(), sala.getAndar());
        } catch (DuplicateKeyException erro) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Já existe uma sala com esse identificador.", erro);
        }

        return sala;
    }

    /**
     * Lista as salas cirúrgicas cadastradas.
     */
    @Transactional(readOnly = true)
    public synchronized List<SalaCirurgica> listarSalas() {
        return List.copyOf(jdbc.query("SELECT * FROM salas_cirurgicas ORDER BY ordem_cadastro",
                (rs, linha) -> new SalaCirurgica(rs.getString("id"), rs.getString("numero"), rs.getInt("andar"))));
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
                    "O procedimento cirúrgico é obrigatório.");
        }

        // Verifica se paciente e cirurgião foram informados.
        if (procedimento.getPaciente() == null
                || procedimento.getCirurgiao() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Paciente e cirurgião são obrigatórios.");
        }

        // Busca o paciente cadastrado.
        Paciente paciente = pacientes.obter(
                procedimento.getPaciente().getId());

        // Busca o profissional cadastrado.
        ProfissionalSaude profissional = profissionais.obter(
                procedimento.getCirurgiao().getId());

        // Garante que o profissional esteja habilitado para cirurgia.
        profissionais.validarHabilitacaoCirurgica(profissional);

        // Converte para Cirurgiao após validar a habilitação.
        Cirurgiao cirurgiao = (Cirurgiao) profissional;

        SalaCirurgica salaSolicitada = procedimento.getSalaCirurgica();

        if (salaSolicitada == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "É necessário informar uma sala cirúrgica.");
        }

        SalaCirurgica salaCadastrada = jdbc.query("SELECT * FROM salas_cirurgicas WHERE id = ?",
                (rs, linha) -> new SalaCirurgica(rs.getString("id"), rs.getString("numero"), rs.getInt("andar")),
                salaSolicitada.getId()).stream().findFirst().orElse(null);

        if (salaCadastrada == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Sala cirúrgica não encontrada.");
        }

        LocalDateTime inicio = procedimento.getDataHoraPrevista();
        LocalDateTime fim = procedimento.getDataHoraFimPrevista();

        if (inicio == null || fim == null || !inicio.isBefore(fim)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Os horários do procedimento são inválidos.");
        }

        // Verifica conflitos com consultas do mesmo paciente ou cirurgião.
        consultas.validarDisponibilidadeParaCirurgia(
                paciente.getId(),
                cirurgiao.getId(),
                inicio,
                fim);

        if (procedimentos.containsKey(procedimento.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Já existe um procedimento com esse identificador.");
        }

        if (existeConflito(salaCadastrada, inicio, fim)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A sala cirúrgica já está reservada nesse horário.");
        }

        procedimento.setSalaCirurgica(salaCadastrada);
        procedimento.setPaciente(paciente);
        procedimento.setCirurgiao(cirurgiao);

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

            LocalDateTime inicioExistente = existente.getDataHoraPrevista();

            LocalDateTime fimExistente = existente.getDataHoraFimPrevista();

            return novoInicio.isBefore(fimExistente)
                    && novoFim.isAfter(inicioExistente);
        });
    }
}