package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.api.atendimento.QuantidadeProfissional;
import com.example.TrabalhoSH.dominio.atendimento.Atendimento;
import com.example.TrabalhoSH.model.ProcedimentoCirurgico;
import com.example.TrabalhoSH.util.ConsultaColecoes;
import java.util.List;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class IndicadorProfissionalService {
    private final JdbcTemplate jdbc;

    public IndicadorProfissionalService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public long contarProcedimentosPorProfissional(List<ProcedimentoCirurgico> procedimentos,
            String idProfissional) {
        Atendimento.validarIdentificador(idProfissional, "Identificador do profissional");
        return ConsultaColecoes.contar(procedimentos,
                p -> p.getCirurgiao() != null && idProfissional.equals(p.getCirurgiao().getId()));
    }

    private record Participacao(String id, String nome, boolean possuiAtendimento) { }

    public List<QuantidadeProfissional> contarAtendimentosPorProfissional() {
        // Cadastro e atendimentos são lidos na mesma instrução/snapshot. LEFT JOIN
        // inclui zeros; UNION ALL conta cada registro uma vez, em qualquer situação.
        var linhas = jdbc.query("""
                SELECT p.id, p.nome, a.profissional_id IS NOT NULL AS possui_atendimento
                FROM profissionais p
                LEFT JOIN (
                    SELECT profissional_id FROM atendimentos
                    UNION ALL
                    SELECT cirurgiao_id AS profissional_id FROM procedimentos_cirurgicos
                ) a ON a.profissional_id = p.id
                ORDER BY p.ordem_cadastro
                """, (rs, linha) -> new Participacao(rs.getString("id"), rs.getString("nome"),
                        rs.getBoolean("possui_atendimento")));
        Function<Participacao, String> grupo = Participacao::id;
        var quantidades = ConsultaColecoes.contarPorGrupo(linhas, Participacao::possuiAtendimento, grupo);
        return linhas.stream().map(p -> new QuantidadeProfissional(p.id(), p.nome(),
                quantidades.getOrDefault(p.id(), 0L))).distinct().toList();
    }
}
