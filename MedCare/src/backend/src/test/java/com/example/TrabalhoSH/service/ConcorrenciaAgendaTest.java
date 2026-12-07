package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.consulta.AlteracaoSituacao;
import com.example.TrabalhoSH.dominio.atendimento.AtendimentoIndisponivelException;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class ConcorrenciaAgendaTest extends AgendaTesteBase {
    @ParameterizedTest
    @CsvSource({"C,C,PACIENTE", "C,C,PROFISSIONAL", "C,S,PACIENTE", "S,C,PROFISSIONAL",
            "S,S,PACIENTE", "S,S,PROFISSIONAL", "S,S,SALA"})
    void apenasUmaOperacaoGravaRecursoDisputado(String primeiro, String segundo, String recurso) throws Exception {
        Runnable a = () -> cadastrar(primeiro, 1, p1, m1, "s1", 8, 10);
        Runnable b = () -> cadastrar(segundo, 2, recurso.equals("PACIENTE") ? p1 : p2,
                recurso.equals("PROFISSIONAL") ? m1 : m2, recurso.equals("SALA") ? "s1" : "s2", 9, 11);
        boolean[] aceitas = disputar(a, b, false);
        assertNotEquals(aceitas[0], aceitas[1]);
        assertEquals(1, totalRegistros());
        assertEquals(1, consultas().listar().size() + cirurgias().listarProcedimentos().size());
    }

    @Test
    void alteracoesDeConsultaCarregamEstadoAtualDentroDoBloqueio() throws Exception {
        var registro = consultas().cadastrar(consulta(p1, m1, 8, 10));
        consultas().alterarSituacao(registro.id(), new AlteracaoSituacao("CONFIRMADA"));
        boolean[] aceitas = disputar(
                () -> consultas().alterarSituacao(registro.id(), new AlteracaoSituacao("EM_ATENDIMENTO")),
                () -> consultas().alterarSituacao(registro.id(), new AlteracaoSituacao("CANCELADA")), true);
        assertNotEquals(aceitas[0], aceitas[1]);
        assertEquals(aceitas[0] ? "EM_ATENDIMENTO" : "CANCELADA",
                jdbc.queryForObject("SELECT situacao FROM atendimentos WHERE id = ?", String.class, registro.id()));
        assertEquals(1, totalRegistros());
    }

    @Test
    void alteracoesDeCirurgiaNaoSobrescrevemConclusaoOuCancelamento() throws Exception {
        cadastrar("S", 1, p1, m1, "s1", 8, 10);
        var iniciada = cirurgias().iniciarProcedimento(1);
        boolean[] aceitas = disputar(() -> cirurgias().concluirProcedimento(1),
                () -> cirurgias().cancelarProcedimento(1), true);
        assertNotEquals(aceitas[0], aceitas[1]);
        var recuperada = cirurgias().listarProcedimentos().get(0);
        assertEquals(aceitas[0] ? SituacaoProcedimento.CONCLUIDO : SituacaoProcedimento.CANCELADO, recuperada.getSituacao());
        assertEquals(iniciada.getDataHoraInicio(), recuperada.getDataHoraInicio());
        if (aceitas[0]) assertNotNull(recuperada.getDataHoraFim());
        else assertNull(recuperada.getDataHoraFim());
        assertEquals(1, totalRegistros());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void bloqueioPermaneceAteCommitOuRollbackDaTransacaoExterna(boolean rollback) throws Exception {
        var gravou = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var segundaPronta = new CountDownLatch(1);
        var sessao1 = new AtomicInteger();
        var sessao2 = new AtomicInteger();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(() -> {
                try {
                    transacao().executeWithoutResult(status -> {
                        sessao1.set(jdbc.queryForObject("SELECT SESSION_ID()", Integer.class));
                        cadastrar("C", 1, p1, m1, "s1", 8, 10);
                        gravou.countDown();
                        aguardar(liberar);
                        if (rollback) throw new RollbackSolicitado();
                    });
                    return true;
                } catch (RollbackSolicitado esperado) {
                    return false;
                }
            });
            var segunda = executor.submit(() -> {
                aguardar(gravou);
                return tentar(() -> transacao().executeWithoutResult(status -> {
                    sessao2.set(jdbc.queryForObject("SELECT SESSION_ID()", Integer.class));
                    segundaPronta.countDown();
                    cadastrar("S", 2, p1, m1, "s1", 8, 10);
                }), false);
            });
            try {
                aguardar(segundaPronta);
                assertNotEquals(sessao1.get(), sessao2.get());
                // Observa o bloqueio real no H2, sem sleep nem suposição sobre escalonamento.
                long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
                boolean bloqueada = false;
                do {
                    bloqueada = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS
                            WHERE SESSION_ID = ? AND BLOCKER_ID = ?
                            """, Integer.class, sessao2.get(), sessao1.get()) == 1;
                    if (bloqueada) break;
                    Thread.onSpinWait();
                } while (System.nanoTime() < limite);
                assertTrue(bloqueada, "A segunda conexão deve aguardar o commit/rollback, mesmo após o método retornar");
                assertFalse(segunda.isDone());
                assertEquals(0, totalRegistros(), "A primeira gravação ainda não foi confirmada");
            } finally {
                liberar.countDown();
            }
            assertEquals(!rollback, primeira.get(10, TimeUnit.SECONDS));
            assertEquals(rollback, segunda.get(10, TimeUnit.SECONDS));
        }
        assertEquals(1, totalRegistros());
        assertEquals(rollback ? 1 : 0, jdbc.queryForObject("SELECT COUNT(*) FROM procedimentos_cirurgicos", Integer.class));
        assertEquals(rollback ? 0 : 1, jdbc.queryForObject("SELECT COUNT(*) FROM atendimentos", Integer.class));
    }

    @Test
    void timeoutDeBloqueioRetorna409SemDetalhesSqlNemGravacaoParcial() throws Exception {
        var gravou = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(() -> transacao().executeWithoutResult(status -> {
                cadastrar("C", 1, p1, m1, "s1", 8, 10);
                gravou.countDown();
                aguardar(liberar);
            }));
            try {
                aguardar(gravou);
                var segunda = executor.submit(() -> assertThrows(ResponseStatusException.class, () ->
                        transacao().executeWithoutResult(status -> {
                            jdbc.execute("SET LOCK_TIMEOUT 100");
                            cadastrar("S", 2, p1, m1, "s1", 8, 10);
                        })));
                var erro = segunda.get(10, TimeUnit.SECONDS);
                assertEquals(409, erro.getStatusCode().value());
                assertEquals("Agenda ocupada por outra operação. Tente novamente.", erro.getReason());
                var resposta = new com.example.TrabalhoSH.api.consulta.ConsultaErros().operacaoIndisponivel(erro);
                assertEquals(409, resposta.getStatusCode().value());
                assertEquals(erro.getReason(), resposta.getBody().mensagem());
            } finally {
                liberar.countDown();
            }
            primeira.get(10, TimeUnit.SECONDS);
        }
        assertEquals(1, totalRegistros());
        assertTrue(cirurgias().listarProcedimentos().isEmpty());
    }

    private boolean[] disputar(Runnable primeira, Runnable segunda, boolean transicao) throws Exception {
        var prontas = new CountDownLatch(2);
        var largada = new CountDownLatch(1);
        Set<Integer> sessoes = ConcurrentHashMap.newKeySet();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(operacao(primeira, prontas, largada, sessoes, transicao));
            var b = executor.submit(operacao(segunda, prontas, largada, sessoes, transicao));
            try {
                aguardar(prontas);
                assertEquals(2, sessoes.size(), "As instâncias devem usar conexões independentes");
            } finally {
                largada.countDown();
            }
            return new boolean[]{a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)};
        }
    }

    private Callable<Boolean> operacao(Runnable acao, CountDownLatch prontas, CountDownLatch largada,
                                      Set<Integer> sessoes, boolean transicao) {
        return () -> tentar(() -> transacao().executeWithoutResult(status -> {
            sessoes.add(jdbc.queryForObject("SELECT SESSION_ID()", Integer.class));
            prontas.countDown();
            aguardar(largada);
            acao.run();
        }), transicao);
    }

    private boolean tentar(Runnable acao, boolean transicao) {
        try {
            acao.run();
            return true;
        } catch (AtendimentoIndisponivelException conflito) {
            return false;
        } catch (ResponseStatusException conflitoSala) {
            // Timeout ou outro erro de infraestrutura não contam como rejeição de negócio bem-sucedida.
            if (conflitoSala.getStatusCode().value() != 409
                    || !"A sala cirúrgica já está reservada nesse horário.".equals(conflitoSala.getReason())) throw conflitoSala;
            return false;
        } catch (IllegalStateException conflitoTransicao) {
            if (!transicao) throw conflitoTransicao;
            return false;
        }
    }

    private TransactionTemplate transacao() {
        return new TransactionTemplate(new DataSourceTransactionManager(banco));
    }

    private static void aguardar(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Tempo excedido aguardando sincronização do teste");
        } catch (InterruptedException erro) {
            Thread.currentThread().interrupt();
            throw new AssertionError(erro);
        }
    }

    private static class RollbackSolicitado extends RuntimeException { }
}
