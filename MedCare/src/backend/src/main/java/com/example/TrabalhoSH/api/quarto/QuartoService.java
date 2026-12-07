package com.example.TrabalhoSH.api.quarto;

import com.example.TrabalhoSH.dominio.internacao.Quarto;
import com.example.TrabalhoSH.dominio.internacao.TipoQuarto;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Persistência de quartos; a ocupação é derivada das internações ativas. */
@Service
public class QuartoService {

    private static final Predicate<QuartoResposta> DISPONIVEL = quarto -> quarto.vagasDisponiveis() > 0;
    private static final Predicate<QuartoResposta> OCUPADO = quarto -> quarto.vagasDisponiveis() == 0;

    private static final String SELECT_QUARTOS = """
            SELECT q.id, q.numero, q.andar, q.tipo, q.capacidade_maxima,
                COUNT(i.id) AS ocupacao_atual
            FROM quartos q
            LEFT JOIN internacoes i ON i.quarto_id = q.id AND i.situacao = 'ATIVA'
            """;

    private final JdbcTemplate jdbc;

    public QuartoService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public QuartoResposta cadastrar(CadastroQuarto entrada) {
        if (entrada == null || entrada.andar() == null || entrada.capacidadeMaxima() == null) {
            throw new IllegalArgumentException("Dados do quarto, andar e capacidade máxima são obrigatórios.");
        }
        String id = UUID.randomUUID().toString();
        Quarto quarto = new Quarto(id, entrada.numero(), entrada.andar(), entrada.tipo(), entrada.capacidadeMaxima());
        try {
            jdbc.update("INSERT INTO quartos (id, numero, andar, tipo, capacidade_maxima) VALUES (?, ?, ?, ?, ?)",
                    quarto.getId(), quarto.getNumero(), quarto.getAndar(), quarto.getTipo().name(),
                    quarto.getCapacidadeMaxima());
        } catch (DuplicateKeyException erro) {
            throw new IllegalStateException("Já existe quarto com este número.", erro);
        }
        return QuartoResposta.de(quarto);
    }

    @Transactional(readOnly = true)
    public List<QuartoResposta> listar() {
        return jdbc.query(SELECT_QUARTOS + " GROUP BY q.id ORDER BY q.andar, q.numero", this::mapearQuarto)
                .stream().map(QuartoResposta::de).toList();
    }

    @Transactional(readOnly = true)
    public List<QuartoResposta> listarDisponiveis() {
        return listar().stream().filter(DISPONIVEL).toList();
    }

    @Transactional(readOnly = true)
    public List<QuartoResposta> listarOcupados() {
        return listar().stream().filter(OCUPADO).toList();
    }

    @Transactional(readOnly = true)
    public IndicadoresQuartosResposta indicadores() {
        List<QuartoResposta> quartos = listar();
        long disponiveis = quartos.stream().filter(DISPONIVEL).count();
        long ocupados = quartos.stream().filter(OCUPADO).count();
        long totalVagas = quartos.stream().mapToLong(QuartoResposta::capacidadeMaxima).sum();
        long vagasDisponiveis = quartos.stream().mapToLong(QuartoResposta::vagasDisponiveis).sum();
        return new IndicadoresQuartosResposta(quartos.size(), disponiveis, ocupados,
                totalVagas, vagasDisponiveis);
    }

    @Transactional(readOnly = true)
    public QuartoResposta buscar(String id) {
        return QuartoResposta.de(obter(id));
    }

    /** Retorna um retrato interno sem aceitar ocupação enviada pelo cliente. */
    @Transactional(readOnly = true)
    public synchronized Quarto obter(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identificador do quarto é obrigatório.");
        }
        return jdbc.query(SELECT_QUARTOS + " WHERE q.id = ? GROUP BY q.id", this::mapearQuarto, id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quarto não encontrado."));
    }

    private Quarto mapearQuarto(java.sql.ResultSet rs, int linha) throws java.sql.SQLException {
        return new Quarto(rs.getString("id"), rs.getString("numero"), rs.getInt("andar"),
                TipoQuarto.valueOf(rs.getString("tipo")), rs.getInt("capacidade_maxima"),
                rs.getInt("ocupacao_atual"));
    }
}
