
package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.model.*;
import com.example.TrabalhoSH.controller.ProfissionalSaudeRequest;
import java.util.List;
import java.util.Locale;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.example.TrabalhoSH.exception.ProfissionalIncompativelException;

/**
 * Cadastro JDBC compartilhado pelos módulos de consultas, cirurgias e internações.
 */
@Service
public class ProfissionalSaudeService {

    private final JdbcTemplate jdbc;

    public ProfissionalSaudeService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<ProfissionalSaude> listar() {
        return List.copyOf(jdbc.query("SELECT * FROM profissionais ORDER BY ordem_cadastro", this::mapear));
    }

    @Transactional
    public ProfissionalSaude cadastrar(ProfissionalSaudeRequest request) {
        ProfissionalSaude profissional = criarProfissional(request);
        String categoria = profissional instanceof Cirurgiao ? "CIRURGIAO"
                : profissional instanceof Especialista ? "ESPECIALISTA" : "CLINICO_GERAL";
        jdbc.update("""
                INSERT INTO profissionais (id, categoria, nome, registro_profissional, especialidade, telefone, email)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, profissional.getId(), categoria, profissional.getNome(),
                profissional.getRegistroProfissional(), profissional.getEspecialidade(),
                profissional.getTelefone(), profissional.getEmail());
        return profissional;
    }

    @Transactional(readOnly = true)
    public ProfissionalSaude obter(String id) {
        return jdbc.query("SELECT * FROM profissionais WHERE id = ?", this::mapear, id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Profissional de saúde não encontrado."));
    }

    private ProfissionalSaude mapear(ResultSet rs, int linha) throws SQLException {
        // Categoria e ID restauram a subclasse usada nas validações existentes.
        ProfissionalSaude profissional = switch (rs.getString("categoria")) {
            case "CLINICO_GERAL" -> new ClinicoGeral(rs.getString("id"));
            case "ESPECIALISTA" -> new Especialista(rs.getString("id"));
            case "CIRURGIAO" -> new Cirurgiao(rs.getString("id"));
            default -> throw new SQLException("Categoria de profissional desconhecida no banco.");
        };
        profissional.setNome(rs.getString("nome"));
        profissional.setRegistroProfissional(rs.getString("registro_profissional"));
        profissional.setEspecialidade(rs.getString("especialidade"));
        profissional.setTelefone(rs.getString("telefone"));
        profissional.setEmail(rs.getString("email"));
        return profissional;
    }

    /**
     * Valida se o profissional possui a especialidade solicitada.
     */
    public void validarEspecialidade(
            ProfissionalSaude profissional,
            String especialidadeSolicitada) {

        if (profissional == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Profissional não encontrado.");
        }

        if (especialidadeSolicitada == null
                || especialidadeSolicitada.isBlank()
                || profissional.getEspecialidade() == null
                || !profissional.getEspecialidade()
                        .equalsIgnoreCase(especialidadeSolicitada.trim())) {

            throw new ProfissionalIncompativelException(
                    "O profissional não possui a especialidade solicitada.");
        }
    }

    /**
     * Verifica se o profissional está habilitado como cirurgião.
     */
    public void validarHabilitacaoCirurgica(
            ProfissionalSaude profissional) {

        if (profissional == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Profissional não encontrado.");
        }

        if (!(profissional instanceof Cirurgiao)) {
            throw new ProfissionalIncompativelException(
                    "Somente cirurgiões podem realizar procedimentos cirúrgicos.");
        }
    }

    /**
     * Cria o profissional de acordo com o tipo recebido na requisição.
     */
    private ProfissionalSaude criarProfissional(
            ProfissionalSaudeRequest request) {

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O corpo da requisição é obrigatório.");
        }

        if (request.getTipo() == null || request.getTipo().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O campo 'tipo' é obrigatório.");
        }

        String tipo = request.getTipo()
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[\\s_-]", "");

        ProfissionalSaude profissional = switch (tipo) {
            case "clinicogeral", "clínicogeral" -> new ClinicoGeral();
            case "especialista" -> new Especialista();
            case "cirurgiao", "cirurgião" -> new Cirurgiao();

            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tipo de profissional inválido. Use 'clinicoGeral', "
                            + "'especialista' ou 'cirurgiao'.");
        };

        if (request.getNome() == null || request.getNome().isBlank()
                || request.getRegistroProfissional() == null || request.getRegistroProfissional().isBlank()) {
            throw new IllegalArgumentException("Nome e registro profissional são obrigatórios.");
        }
        if (!(profissional instanceof ClinicoGeral)
                && (request.getEspecialidade() == null || request.getEspecialidade().isBlank())) {
            throw new IllegalArgumentException("Especialidade é obrigatória para especialistas e cirurgiões.");
        }
        profissional.setNome(request.getNome());
        profissional.setRegistroProfissional(
                request.getRegistroProfissional());
        profissional.setEspecialidade(request.getEspecialidade());
        profissional.setTelefone(request.getTelefone());
        profissional.setEmail(request.getEmail());

        return profissional;
    }
}