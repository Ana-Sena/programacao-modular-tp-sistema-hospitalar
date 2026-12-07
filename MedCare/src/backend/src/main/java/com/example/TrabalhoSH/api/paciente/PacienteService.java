package com.example.TrabalhoSH.api.paciente;

import com.example.TrabalhoSH.dominio.paciente.Endereco;
import com.example.TrabalhoSH.dominio.paciente.Paciente;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Persistência de pacientes e endereços no banco hospitalar. */
@Service
public class PacienteService {

    private final JdbcTemplate jdbc;

    public PacienteService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public PacienteResposta cadastrar(CadastroPaciente entrada) {
        if (entrada == null) {
            throw new IllegalArgumentException("Os dados do paciente são obrigatórios.");
        }
        Paciente paciente = new Paciente(UUID.randomUUID().toString(), entrada.nome(), entrada.cpf(),
                entrada.dataNascimento(), entrada.telefone(), entrada.email(), entrada.endereco());
        try {
            inserir(paciente);
        } catch (DuplicateKeyException erro) {
            throw new IllegalStateException("Já existe paciente com este CPF.", erro);
        }
        return PacienteResposta.de(paciente);
    }

    @Transactional(readOnly = true)
    public List<PacienteResposta> listar() {
        return jdbc.query("SELECT * FROM pacientes ORDER BY nome, id", (rs, linha) ->
                PacienteResposta.de(mapear(rs)));
    }

    @Transactional(readOnly = true)
    public PacienteResposta buscar(String id) {
        return PacienteResposta.de(obter(id));
    }

    @Transactional
    public PacienteResposta atualizar(String id, AtualizacaoPaciente entrada) {
        Paciente paciente = obter(id);
        if (entrada == null) {
            throw new IllegalArgumentException("Os dados de atualização são obrigatórios.");
        }
        paciente.atualizar(entrada.nome(), paciente.getDataNascimento(), entrada.telefone(),
                entrada.email(), entrada.endereco());
        atualizar(paciente);
        return PacienteResposta.de(paciente);
    }

    /** Uso interno pelos módulos que associam um paciente cadastrado. */
    @Transactional(readOnly = true)
    public Paciente obter(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identificador do paciente é obrigatório.");
        }
        return jdbc.query("SELECT * FROM pacientes WHERE id = ?", (rs, linha) -> mapear(rs), id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paciente não encontrado."));
    }

    private void inserir(Paciente paciente) {
        Endereco endereco = paciente.getEndereco();
        jdbc.update("""
                INSERT INTO pacientes (id, nome, cpf, data_nascimento, telefone, email,
                    endereco_logradouro, endereco_numero, endereco_complemento, endereco_bairro,
                    endereco_cidade, endereco_uf, endereco_cep)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, paciente.getId(), paciente.getNome(), paciente.getCpf(), paciente.getDataNascimento(),
                paciente.getTelefone(), paciente.getEmail(), endereco.logradouro(), endereco.numero(),
                endereco.complemento(), endereco.bairro(), endereco.cidade(), endereco.uf(), endereco.cep());
    }

    private void atualizar(Paciente paciente) {
        Endereco endereco = paciente.getEndereco();
        jdbc.update("""
                UPDATE pacientes SET nome = ?, telefone = ?, email = ?, endereco_logradouro = ?,
                    endereco_numero = ?, endereco_complemento = ?, endereco_bairro = ?, endereco_cidade = ?,
                    endereco_uf = ?, endereco_cep = ? WHERE id = ?
                """, paciente.getNome(), paciente.getTelefone(), paciente.getEmail(), endereco.logradouro(),
                endereco.numero(), endereco.complemento(), endereco.bairro(), endereco.cidade(), endereco.uf(),
                endereco.cep(), paciente.getId());
    }

    private Paciente mapear(ResultSet rs) throws SQLException {
        Endereco endereco = new Endereco(rs.getString("endereco_logradouro"), rs.getString("endereco_numero"),
                rs.getString("endereco_complemento"), rs.getString("endereco_bairro"),
                rs.getString("endereco_cidade"), rs.getString("endereco_uf"), rs.getString("endereco_cep"));
        return new Paciente(rs.getString("id"), rs.getString("nome"), rs.getString("cpf"),
                rs.getDate("data_nascimento").toLocalDate(), rs.getString("telefone"),
                rs.getString("email"), endereco);
    }
}
