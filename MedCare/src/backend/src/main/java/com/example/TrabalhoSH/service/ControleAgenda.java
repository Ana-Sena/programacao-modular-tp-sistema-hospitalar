package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.dominio.atendimento.ValidadorAgendamento;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import java.sql.Connection;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Agenda compartilhada no banco, independente dos serviços que gravam os atendimentos. */
public final class ControleAgenda {
    public enum Modulo { CONSULTA, CIRURGIA }
    public record Referencia(Modulo modulo, String id) { }

    private record Ocupacao(Referencia referencia, String paciente, String profissional, String sala,
                            LocalDateTime inicio, LocalDateTime fim) { }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transacao;

    public ControleAgenda(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        var gerenciador = new DataSourceTransactionManager(Objects.requireNonNull(jdbc.getDataSource()));
        gerenciador.setValidateExistingTransaction(true);
        transacao = new TransactionTemplate(gerenciador);
    }

    public <T> T executar(Supplier<T> operacao) {
        try {
            return transacao.execute(status -> {
                // Em transações externas também verificamos o isolamento efetivo: uma
                // fotografia anterior ao bloqueio não pode ocultar o último commit.
                jdbc.execute((ConnectionCallback<Void>) conexao -> {
                    if (conexao.getTransactionIsolation() != Connection.TRANSACTION_READ_COMMITTED) {
                        throw new IllegalStateException("A agenda requer isolamento READ_COMMITTED.");
                    }
                    return null;
                });
                // Linha 1 protege internações; linha 2 protege toda a agenda. O bloqueio
                // permanece até o commit/rollback, inclusive quando participamos de uma transação externa.
                jdbc.queryForObject("SELECT id FROM hospital_lock WHERE id = 2 FOR UPDATE", Integer.class);
                return operacao.get();
            });
        } catch (PessimisticLockingFailureException | QueryTimeoutException erro) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Agenda ocupada por outra operação. Tente novamente.", erro);
        }
    }

    /** Deve ser chamada dentro de executar, antes da gravação, sem liberar o bloqueio. */
    public void validar(Referencia ignorada, String paciente, String profissional, String sala,
                        LocalDateTime inicio, LocalDateTime fim) {
        ValidadorAgendamento.validarIntervalo(inicio, fim);
        var ocupacoes = new ArrayList<>(jdbc.query("""
                SELECT id, paciente_id, profissional_id, data_consulta, horario, data_hora_fim
                FROM atendimentos
                WHERE modalidade <> 'EMERGENCIA' AND situacao <> 'CANCELADA' AND situacao <> 'NAO_COMPARECEU'
                """, (rs, linha) -> new Ocupacao(new Referencia(Modulo.CONSULTA, rs.getString("id")),
                rs.getString("paciente_id"), rs.getString("profissional_id"), null,
                rs.getObject("data_consulta", LocalDate.class).atTime(rs.getObject("horario", LocalTime.class)),
                rs.getObject("data_hora_fim", LocalDateTime.class))));
        ocupacoes.addAll(jdbc.query("""
                SELECT id, paciente_id, cirurgiao_id, sala_id, inicio_previsto, fim_previsto
                FROM procedimentos_cirurgicos WHERE situacao <> 'CANCELADO'
                """, (rs, linha) -> new Ocupacao(new Referencia(Modulo.CIRURGIA, Integer.toString(rs.getInt("id"))),
                rs.getString("paciente_id"), rs.getString("cirurgiao_id"), rs.getString("sala_id"),
                rs.getObject("inicio_previsto", LocalDateTime.class), rs.getObject("fim_previsto", LocalDateTime.class))));
        for (var outra : ocupacoes) {
            if (outra.referencia().equals(ignorada)) continue;
            // [início, fim): extremidades iguais permitem reservas consecutivas.
            if (sala != null && sala.equals(outra.sala())
                    && inicio.isBefore(outra.fim()) && outra.inicio().isBefore(fim)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "A sala cirúrgica já está reservada nesse horário.");
            }
            ValidadorAgendamento.validarConflito(inicio, fim, paciente, profissional,
                    outra.inicio(), outra.fim(), outra.paciente(), outra.profissional());
        }
    }
}
