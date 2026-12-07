package com.example.TrabalhoSH.dominio.atendimento;

import java.time.LocalDate;
import java.time.LocalTime;

/** Atendimento de emergência com uma prioridade definida. */
public class AtendimentoEmergencia extends Atendimento {

    private final PrioridadeEmergencia prioridade;
    private SituacaoEmergencia situacao;

    public AtendimentoEmergencia(LocalDate data, LocalTime horario, String pacienteId,
                            String medicoResponsavelId, PrioridadeEmergencia prioridade) {
        this(data, horario, pacienteId, medicoResponsavelId, prioridade, SituacaoEmergencia.AGUARDANDO_AVALIACAO);
    }

    private AtendimentoEmergencia(LocalDate data, LocalTime horario, String pacienteId,
            String medicoResponsavelId, PrioridadeEmergencia prioridade, SituacaoEmergencia situacao) {
        super(data, horario, pacienteId, medicoResponsavelId);
        this.prioridade = prioridade;
        this.situacao = java.util.Objects.requireNonNull(situacao);
    }

    /** Restaura a situação sem exigir agendamento nem executar atendimento novamente. */
    public static AtendimentoEmergencia reconstituir(LocalDate data, LocalTime horario, String pacienteId,
            String medicoResponsavelId, PrioridadeEmergencia prioridade, SituacaoEmergencia situacao) {
        var emergencia = new AtendimentoEmergencia(data, horario, pacienteId, medicoResponsavelId, prioridade, situacao);
        emergencia.validarEstrutura();
        return emergencia;
    }

    public PrioridadeEmergencia getPrioridade() {
        return prioridade;
    }

    public SituacaoEmergencia getSituacao() {
        return situacao;
    }

    /** Início imediato a partir da espera, sem agendamento ou confirmação prévios. */
    public final void iniciarAtendimento() {
        if (situacao == SituacaoEmergencia.EM_ATENDIMENTO) {
            return;
        }
        if (situacao != SituacaoEmergencia.AGUARDANDO_AVALIACAO) {
            throw new IllegalStateException("Uma emergência concluída não pode ser reiniciada.");
        }
        // Não altera o estado se os dados obrigatórios ou a prioridade forem inválidos.
        validarCondicoes(null);
        situacao = SituacaoEmergencia.EM_ATENDIMENTO;
    }

    public final void concluirAtendimento() {
        if (situacao == SituacaoEmergencia.CONCLUIDA) {
            return;
        }
        if (situacao != SituacaoEmergencia.EM_ATENDIMENTO) {
            throw new IllegalStateException("A emergência precisa estar em atendimento para ser concluída.");
        }
        situacao = SituacaoEmergencia.CONCLUIDA;
    }

    @Override
    public void validarCondicoes(String especialidadeProfissional) {
        validarEstrutura();
    }

    @Override
    protected void validarDadosEspecificos() {
        if (prioridade == null) {
            throw new IllegalArgumentException("Prioridade é obrigatória.");
        }
    }
}
