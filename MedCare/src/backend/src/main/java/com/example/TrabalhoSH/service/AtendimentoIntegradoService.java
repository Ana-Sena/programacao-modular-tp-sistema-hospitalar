package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.atendimento.*;
import com.example.TrabalhoSH.dominio.atendimento.Atendimento;
import com.example.TrabalhoSH.dominio.atendimento.SituacaoConsulta;
import com.example.TrabalhoSH.dominio.atendimento.SituacaoEmergencia;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import com.example.TrabalhoSH.util.ConsultaColecoes;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AtendimentoIntegradoService {
    private final JdbcTemplate jdbc;

    public AtendimentoIntegradoService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<AtendimentoResumo> listar(String pacienteId, String medicoResponsavelId,
            String situacao, String modalidade) {
        var criterio = criterios(pacienteId, medicoResponsavelId, situacao, modalidade);
        return ConsultaColecoes.filtrarEOrdenar(registros(), criterio, (a, b) -> 0);
    }

    public List<QuantidadeModalidadeIntegrada> contarPorModalidade(String situacao) {
        var criterio = criterios(null, null, situacao, null);
        Function<AtendimentoResumo, ModalidadeAtendimento> grupo = AtendimentoResumo::modalidade;
        var quantidades = ConsultaColecoes.contarPorGrupo(registros(), criterio, grupo);
        return Arrays.stream(ModalidadeAtendimento.values())
                .map(m -> new QuantidadeModalidadeIntegrada(m, quantidades.getOrDefault(m, 0L))).toList();
    }

    private List<AtendimentoResumo> registros() {
        // Um único SELECT obtém uma visão consistente das duas tabelas no H2.
        // UNION ALL mantém registros distintos, inclusive IDs numericamente iguais.
        return List.copyOf(jdbc.query("""
                SELECT id AS id_consulta, CAST(NULL AS INTEGER) AS id_cirurgia, modalidade,
                       paciente_id, profissional_id, CAST(data_consulta || ' ' || horario AS TIMESTAMP(9)) AS inicio,
                       data_hora_fim AS fim, situacao, 0 AS origem, ordem_cadastro
                FROM atendimentos
                UNION ALL
                SELECT CAST(NULL AS VARCHAR) AS id_consulta, id AS id_cirurgia, 'CIRURGIA',
                       paciente_id, cirurgiao_id, inicio_previsto, fim_previsto, situacao, 1 AS origem, ordem_cadastro
                FROM procedimentos_cirurgicos
                ORDER BY origem, ordem_cadastro
                """, (rs, linha) -> {
            var modalidade = ModalidadeAtendimento.valueOf(rs.getString("modalidade"));
            Object id = modalidade == ModalidadeAtendimento.CIRURGIA
                    ? rs.getInt("id_cirurgia") : rs.getString("id_consulta");
            return new AtendimentoResumo(id, modalidade, rs.getString("paciente_id"),
                    rs.getString("profissional_id"), rs.getObject("inicio", LocalDateTime.class),
                    rs.getObject("fim", LocalDateTime.class), rs.getString("situacao"));
        }));
    }

    private static Predicate<AtendimentoResumo> criterios(String pacienteId, String profissionalId,
            String situacao, String modalidade) {
        Predicate<AtendimentoResumo> criterio = a -> true;
        if (pacienteId != null) {
            Atendimento.validarIdentificador(pacienteId, "Identificador do paciente");
            criterio = criterio.and(a -> pacienteId.equals(a.pacienteId()));
        }
        if (profissionalId != null) {
            Atendimento.validarIdentificador(profissionalId, "Identificador do médico responsável");
            criterio = criterio.and(a -> profissionalId.equals(a.medicoResponsavelId()));
        }
        final ModalidadeAtendimento selecionada;
        try {
            selecionada = modalidade == null ? null : ModalidadeAtendimento.valueOf(modalidade);
        } catch (IllegalArgumentException erro) {
            throw new IllegalArgumentException("Modalidade de atendimento inválida.");
        }
        if (selecionada != null) criterio = criterio.and(a -> a.modalidade() == selecionada);
        if (situacao != null) {
            boolean aceita = selecionada == null
                    ? Arrays.stream(ModalidadeAtendimento.values()).anyMatch(m -> aceitaSituacao(m, situacao))
                    : aceitaSituacao(selecionada, situacao);
            if (!aceita) throw new IllegalArgumentException("Situação inválida ou incompatível com a modalidade.");
            criterio = criterio.and(a -> situacao.equals(a.situacao()));
        }
        return criterio;
    }

    private static boolean aceitaSituacao(ModalidadeAtendimento modalidade, String situacao) {
        // Cada modalidade conserva o enum de seu domínio; não traduzimos CONCLUIDO para CONCLUIDA.
        Enum<?>[] valores = switch (modalidade) {
            case ROTINA, ESPECIALIZADA -> SituacaoConsulta.values();
            case EMERGENCIA -> SituacaoEmergencia.values();
            case CIRURGIA -> SituacaoProcedimento.values();
        };
        return Arrays.stream(valores).anyMatch(v -> v.name().equals(situacao));
    }
}
