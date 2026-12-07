package com.example.TrabalhoSH.api.consulta;

import com.example.TrabalhoSH.dominio.atendimento.*;
import com.example.TrabalhoSH.api.paciente.PacienteService;
import com.example.TrabalhoSH.service.ProfissionalSaudeService;
import com.example.TrabalhoSH.util.ConsultaColecoes;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.Function;
import java.util.Arrays;
import java.util.Comparator;
import java.util.function.Predicate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;
import org.springframework.web.server.ResponseStatusException;

/** Persistência JDBC; filtros e indicadores continuam usando os critérios do domínio. */
@Service
@Transactional(readOnly = true)
public class ConsultaService {

    private final JdbcTemplate jdbc;

    private final PacienteService pacientes;
    private final ProfissionalSaudeService profissionais;

    public ConsultaService(PacienteService pacientes, ProfissionalSaudeService profissionais, JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.pacientes = pacientes;
        this.profissionais = profissionais;
    }

    // O monitor local não substitui a futura proteção da agenda entre módulos/instâncias.
    @Transactional
    public synchronized ConsultaResposta cadastrar(CadastroConsulta entrada) {
        if (entrada == null) {
            throw new IllegalArgumentException("Os dados do cadastro são obrigatórios.");
        }
        ModalidadeConsulta modalidade = lerEnum(ModalidadeConsulta.class, entrada.modalidade(), "Modalidade");
        PrioridadeEmergencia prioridade = entrada.prioridade() == null ? null
                : lerEnum(PrioridadeEmergencia.class, entrada.prioridade(), "Prioridade");
        Atendimento atendimento = switch (modalidade) {
            case ROTINA -> new ConsultaRotina(entrada.data(), entrada.horario(), entrada.pacienteId(),
                    entrada.medicoResponsavelId(), entrada.motivo(), entrada.observacoes(), entrada.dataHoraFim());
            case ESPECIALIZADA -> new ConsultaEspecializada(entrada.data(), entrada.horario(), entrada.pacienteId(),
                    entrada.medicoResponsavelId(), entrada.especialidade(), entrada.observacoes(),
                    entrada.dataHoraFim());
            case EMERGENCIA -> new AtendimentoEmergencia(entrada.data(), entrada.horario(), entrada.pacienteId(),
                    entrada.medicoResponsavelId(), prioridade);
        };
        atendimento.validarEstrutura();
        pacientes.obter(atendimento.getPacienteId());
        profissionais.obter(atendimento.getMedicoResponsavelId());
        String especialidadeProfissional = atendimento instanceof ConsultaEspecializada
                ? obterEspecialidadeProfissional(atendimento.getMedicoResponsavelId())
                : null;
        atendimento.validarCondicoes(especialidadeProfissional);
        if (atendimento instanceof Consulta consulta) {
            validarDisponibilidade(null, consulta);
        }
        // Só publica o registro depois de todas as validações, preservando a situação
        // do domínio.
        String id = UUID.randomUUID().toString();
        ConsultaResposta resposta = ConsultaResposta.de(id, atendimento);
        jdbc.update("""
                INSERT INTO atendimentos (id, modalidade, paciente_id, profissional_id, data_consulta, horario,
                    data_hora_fim, situacao, motivo, observacoes, especialidade, prioridade)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, resposta.modalidade().name(), resposta.pacienteId(), resposta.medicoResponsavelId(),
                resposta.data(), resposta.horario(), resposta.dataHoraFim(), resposta.situacao(), resposta.motivo(),
                resposta.observacoes(), resposta.especialidade(), resposta.prioridade() == null ? null : resposta.prioridade().name());
        return resposta;
    }

    public synchronized List<ConsultaResposta> listar() {
        return listar(null, null, null);
    }

    public synchronized List<ConsultaResposta> listar(String pacienteId, String medicoResponsavelId,
            String situacao) {
        // Comparador neutro: a ordenação estável mantém a ordem de inserção da listagem
        // original.
        return ConsultaColecoes.filtrarEOrdenar(respostas(),
                criterios(pacienteId, medicoResponsavelId, situacao), (a, b) -> 0);
    }

    public synchronized List<ConsultaResposta> listarEmergencias(String pacienteId,
            String medicoResponsavelId, String situacao) {
        Predicate<ConsultaResposta> filtro = criterios(pacienteId, medicoResponsavelId, situacao)
                .and(atendimento -> atendimento.modalidade() == ModalidadeConsulta.EMERGENCIA);
        // Usa a entrada registrada (data + horario), não o instante em que a consulta é
        // feita.
        Comparator<ConsultaResposta> ordem = Comparator
                .comparingInt((ConsultaResposta atendimento) -> ordemPrioridade(atendimento.prioridade()))
                .thenComparing(ConsultaResposta::data)
                .thenComparing(ConsultaResposta::horario)
                .thenComparing(ConsultaResposta::id);
        return ConsultaColecoes.filtrarEOrdenar(respostas(), filtro, ordem);
    }

    public synchronized ConsultasRealizadasResposta contarRealizadas(LocalDate dataInicial, LocalDate dataFinal) {
        if (dataInicial == null || dataFinal == null || dataFinal.isBefore(dataInicial)) {
            throw new IllegalArgumentException(
                    "Informe data inicial e final, com a final igual ou posterior à inicial.");
        }
        // Não há data efetiva de realização: utiliza a data registrada da consulta,
        // incluindo os limites.
        Predicate<ConsultaResposta> realizadas = criterios(null, null, SituacaoConsulta.CONCLUIDA.name())
                .and(atendimento -> atendimento.modalidade() == ModalidadeConsulta.ROTINA
                        || atendimento.modalidade() == ModalidadeConsulta.ESPECIALIZADA)
                .and(atendimento -> !atendimento.data().isBefore(dataInicial)
                        && !atendimento.data().isAfter(dataFinal));
        return new ConsultasRealizadasResposta(dataInicial, dataFinal,
                ConsultaColecoes.contar(respostas(), realizadas));
    }

    public synchronized List<QuantidadeModalidadeResposta> contarPorModalidade(String situacao) {
        // Sem situação, o predicado aceita todas, inclusive canceladas e não
        // comparecimentos.
        Predicate<ConsultaResposta> filtro = criterios(null, null, situacao);
        Function<ConsultaResposta, ModalidadeConsulta> agrupamento = ConsultaResposta::modalidade;
        Map<ModalidadeConsulta, Long> quantidades = ConsultaColecoes.contarPorGrupo(respostas(), filtro, agrupamento);
        // Percorrer o enum garante a presença das modalidades sem registros, com zero.
        return Arrays.stream(ModalidadeConsulta.values())
                .map(modalidade -> new QuantidadeModalidadeResposta(modalidade,
                        quantidades.getOrDefault(modalidade, 0L)))
                .toList();
    }

    private List<ConsultaResposta> respostas() {
        return registros().stream().map(registro -> ConsultaResposta.de(registro.id(), registro.atendimento())).toList();
    }

    private static Predicate<ConsultaResposta> criterios(String pacienteId,
            String medicoResponsavelId, String situacao) {
        Predicate<ConsultaResposta> filtro = atendimento -> true;
        // Cada and exige que TODOS os parâmetros informados sejam satisfeitos.
        if (pacienteId != null) {
            Atendimento.validarIdentificador(pacienteId, "Identificador do paciente");
            filtro = filtro.and(atendimento -> pacienteId.equals(atendimento.pacienteId()));
        }
        if (medicoResponsavelId != null) {
            Atendimento.validarIdentificador(medicoResponsavelId, "Identificador do médico responsável");
            filtro = filtro.and(atendimento -> medicoResponsavelId.equals(atendimento.medicoResponsavelId()));
        }
        if (situacao != null) {
            boolean conhecida = Arrays.stream(SituacaoConsulta.values())
                    .anyMatch(valor -> valor.name().equals(situacao))
                    || Arrays.stream(SituacaoEmergencia.values()).anyMatch(valor -> valor.name().equals(situacao));
            if (!conhecida) {
                throw new IllegalArgumentException("Situação desconhecida: " + situacao + ".");
            }
            filtro = filtro.and(atendimento -> situacao.equals(atendimento.situacao()));
        }
        return filtro;
    }

    private static int ordemPrioridade(PrioridadeEmergencia prioridade) {
        // Ordem clínica explícita, independente da posição das constantes no enum.
        return switch (prioridade) {
            case CRITICA -> 0;
            case ALTA -> 1;
            case MODERADA -> 2;
            case BAIXA -> 3;
        };
    }

    public synchronized ConsultaResposta buscar(String id) {
        return ConsultaResposta.de(id, obter(id));
    }

    @Transactional
    public synchronized ConsultaResposta alterarSituacao(String id, AlteracaoSituacao entrada) {
        Atendimento atendimento = obter(id);
        if (entrada == null) {
            throw new IllegalArgumentException("A nova situação é obrigatória.");
        }
        if (atendimento instanceof Consulta consulta) {
            SituacaoConsulta destino = lerEnum(SituacaoConsulta.class, entrada.situacao(), "Situação da consulta");
            String especialidadeProfissional = null;
            if (consulta instanceof ConsultaEspecializada
                    && consulta.getSituacao() == SituacaoConsulta.CONFIRMADA
                    && destino == SituacaoConsulta.EM_ATENDIMENTO) {
                especialidadeProfissional = obterEspecialidadeProfissional(consulta.getMedicoResponsavelId());
            }
            // Verifica antes da mutação; a rejeição preserva a situação anterior.
            if (Consulta.ocupaAgenda(destino)) {
                validarDisponibilidade(id, consulta);
            }
            consulta.alterarSituacao(destino, especialidadeProfissional);
        } else {
            AtendimentoEmergencia emergencia = (AtendimentoEmergencia) atendimento;
            SituacaoEmergencia destino = lerEnum(SituacaoEmergencia.class, entrada.situacao(),
                    "Situação da emergência");
            switch (destino) {
                case EM_ATENDIMENTO -> emergencia.iniciarAtendimento();
                case CONCLUIDA -> emergencia.concluirAtendimento();
                case AGUARDANDO_AVALIACAO -> {
                    if (emergencia.getSituacao() != destino) {
                        throw new IllegalStateException(
                                "Não é permitido retornar a emergência à espera por avaliação.");
                    }
                }
            }
        }
        ConsultaResposta resposta = ConsultaResposta.de(id, atendimento);
        jdbc.update("UPDATE atendimentos SET situacao = ? WHERE id = ?", resposta.situacao(), id);
        return resposta;
    }

    private void validarDisponibilidade(String idIgnorado, Consulta consulta) {
        ValidadorAgendamento.validarIntervalo(consulta.getDataHoraInicio(), consulta.getDataHoraFim());
        for (var registro : registros()) {
            if (!registro.id().equals(idIgnorado)
                    && registro.atendimento() instanceof Consulta outra
                    && Consulta.ocupaAgenda(outra.getSituacao())) {
                ValidadorAgendamento.validarConflito(consulta.getDataHoraInicio(), consulta.getDataHoraFim(),
                        consulta.getPacienteId(), consulta.getMedicoResponsavelId(),
                        outra.getDataHoraInicio(), outra.getDataHoraFim(),
                        outra.getPacienteId(), outra.getMedicoResponsavelId());
            }
        }
    }

    /**
     * Verifica se uma cirurgia pode ser agendada sem conflitar
     * com consultas já registradas para o mesmo paciente ou profissional.
     */
    public synchronized void validarDisponibilidadeParaCirurgia(
            String pacienteId,
            String profissionalId,
            LocalDateTime inicio,
            LocalDateTime fim) {

        ValidadorAgendamento.validarIntervalo(inicio, fim);

        for (var registro : registros()) {
            Atendimento atendimento = registro.atendimento();

            if (atendimento instanceof Consulta consulta
                    && Consulta.ocupaAgenda(consulta.getSituacao())) {

                ValidadorAgendamento.validarConflito(
                        inicio,
                        fim,
                        pacienteId,
                        profissionalId,
                        consulta.getDataHoraInicio(),
                        consulta.getDataHoraFim(),
                        consulta.getPacienteId(),
                        consulta.getMedicoResponsavelId());
            }
        }
    }

    private Atendimento obter(String id) {
        return jdbc.query("SELECT * FROM atendimentos WHERE id = ?", this::mapear, id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Registro de consulta não encontrado."));
    }

    private record Registro(String id, Atendimento atendimento) { }

    private List<Registro> registros() {
        return jdbc.query("SELECT * FROM atendimentos ORDER BY ordem_cadastro",
                (rs, linha) -> new Registro(rs.getString("id"), mapear(rs, linha)));
    }

    private Atendimento mapear(ResultSet rs, int linha) throws SQLException {
        LocalDate data = rs.getObject("data_consulta", LocalDate.class);
        LocalTime horario = rs.getObject("horario", LocalTime.class);
        String paciente = rs.getString("paciente_id");
        String profissional = rs.getString("profissional_id");
        String situacao = rs.getString("situacao");
        LocalDateTime fim = rs.getObject("data_hora_fim", LocalDateTime.class);
        return switch (ModalidadeConsulta.valueOf(rs.getString("modalidade"))) {
            case ROTINA -> ConsultaRotina.reconstituir(data, horario, paciente, profissional,
                    rs.getString("motivo"), rs.getString("observacoes"), fim, SituacaoConsulta.valueOf(situacao));
            case ESPECIALIZADA -> ConsultaEspecializada.reconstituir(data, horario, paciente, profissional,
                    rs.getString("especialidade"), rs.getString("observacoes"), fim, SituacaoConsulta.valueOf(situacao));
            case EMERGENCIA -> AtendimentoEmergencia.reconstituir(data, horario, paciente, profissional,
                    PrioridadeEmergencia.valueOf(rs.getString("prioridade")), SituacaoEmergencia.valueOf(situacao));
        };
    }

    private String obterEspecialidadeProfissional(String medicoId) {
        return profissionais.obter(medicoId).getEspecialidade();
    }

    private static <E extends Enum<E>> E lerEnum(Class<E> tipo, String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(campo + " é obrigatória.");
        }
        try {
            return Enum.valueOf(tipo, valor);
        } catch (IllegalArgumentException erro) {
            throw new IllegalArgumentException(campo + " desconhecida. Valores aceitos: "
                    + java.util.Arrays.toString(tipo.getEnumConstants()) + ".");
        }
    }

}
