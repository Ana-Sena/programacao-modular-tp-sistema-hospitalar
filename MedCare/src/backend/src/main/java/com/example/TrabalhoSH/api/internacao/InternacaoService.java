package com.example.TrabalhoSH.api.internacao;

import com.example.TrabalhoSH.api.paciente.PacienteService;
import com.example.TrabalhoSH.api.quarto.QuartoService;
import com.example.TrabalhoSH.dominio.internacao.Internacao;
import com.example.TrabalhoSH.dominio.internacao.Quarto;
import com.example.TrabalhoSH.dominio.internacao.QuartoSemVagasException;
import com.example.TrabalhoSH.dominio.internacao.SituacaoInternacao;
import com.example.TrabalhoSH.dominio.paciente.Paciente;
import com.example.TrabalhoSH.service.ProfissionalSaudeService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Internações e altas são transacionais e mantêm o histórico no banco. */
@Service
public class InternacaoService {

    private final JdbcTemplate jdbc;
    private final PacienteService pacientes;
    private final QuartoService quartos;
    private final ProfissionalSaudeService profissionais;

    public InternacaoService(JdbcTemplate jdbc, PacienteService pacientes, QuartoService quartos,
                             ProfissionalSaudeService profissionais) {
        this.jdbc = jdbc;
        this.pacientes = pacientes;
        this.quartos = quartos;
        this.profissionais = profissionais;
    }

    @Transactional
    public InternacaoResposta cadastrar(CadastroInternacao entrada) {
        bloquearOperacoesDeInternacao();
        if (entrada == null || entrada.pacienteId() == null || entrada.pacienteId().isBlank()
                || entrada.quartoId() == null || entrada.quartoId().isBlank()) {
            throw new IllegalArgumentException("Os dados da internação, paciente e quarto são obrigatórios.");
        }
        if (entrada.medicoResponsavelId() == null || entrada.medicoResponsavelId().isBlank()) {
            throw new IllegalArgumentException("Identificador do médico responsável é obrigatório.");
        }
        profissionais.obter(entrada.medicoResponsavelId());
        Paciente paciente = pacientes.obter(entrada.pacienteId());
        Quarto quarto = quartos.obter(entrada.quartoId());
        Integer ativa = jdbc.queryForObject("""
                SELECT COUNT(*) FROM internacoes WHERE paciente_id = ? AND situacao = 'ATIVA'
                """, Integer.class, paciente.getId());
        if (ativa != null && ativa > 0) {
            throw new IllegalStateException("Paciente já possui uma internação ativa.");
        }
        if (!quarto.possuiVaga()) {
            throw new QuartoSemVagasException("Quarto sem vagas disponíveis.");
        }
        Internacao internacao = new Internacao(UUID.randomUUID().toString(), paciente,
                entrada.medicoResponsavelId(), quarto, entrada.dataEntrada(),
                entrada.dataPrevistaAlta(), entrada.observacoes());
        jdbc.update("""
                INSERT INTO internacoes (id, paciente_id, medico_responsavel_id, quarto_id,
                    data_entrada, data_prevista_alta, data_efetiva_alta, observacoes, situacao)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?, ?)
                """, internacao.getId(), paciente.getId(), internacao.getMedicoResponsavelId(), quarto.getId(),
                internacao.getDataEntrada(), internacao.getDataPrevistaAlta(), internacao.getObservacoes(),
                SituacaoInternacao.ATIVA.name());
        return InternacaoResposta.de(internacao);
    }

    @Transactional(readOnly = true)
    public List<InternacaoResposta> listar() {
        return jdbc.query("SELECT * FROM internacoes ORDER BY data_entrada DESC, id", this::mapearResposta);
    }

    @Transactional(readOnly = true)
    public List<InternacaoResposta> listarPorPaciente(String pacienteId) {
        return jdbc.query("SELECT * FROM internacoes WHERE paciente_id = ? ORDER BY data_entrada DESC, id",
                this::mapearResposta, pacienteId);
    }

    @Transactional(readOnly = true)
    public InternacaoResposta buscar(String id) {
        return obter(id);
    }

    @Transactional
    public InternacaoResposta alterarSituacao(String id, AlteracaoSituacao entrada) {
        bloquearOperacoesDeInternacao();
        InternacaoResposta internacao = obter(id);
        if (entrada == null || entrada.situacao() == null) {
            throw new IllegalArgumentException("A situação da internação é obrigatória.");
        }
        if (entrada.situacao() == SituacaoInternacao.ALTA) {
            validarDataAlta(internacao, entrada.dataEfetivaAlta());
            if (internacao.situacao() == SituacaoInternacao.ALTA) {
                if (entrada.dataEfetivaAlta().equals(internacao.dataEfetivaAlta())) {
                    return internacao;
                }
                throw new IllegalStateException("A internação já recebeu alta; sua data não pode ser alterada.");
            }
            jdbc.update("UPDATE internacoes SET data_efetiva_alta = ?, situacao = 'ALTA' WHERE id = ?",
                    entrada.dataEfetivaAlta(), internacao.id());
        } else {
            if (entrada.dataEfetivaAlta() != null) {
                throw new IllegalArgumentException("Uma internação ativa não pode possuir data efetiva de alta.");
            }
            if (internacao.situacao() != SituacaoInternacao.ATIVA) {
                throw new IllegalStateException("Não é permitido reabrir uma internação após a alta.");
            }
        }
        return obter(id);
    }

    private void validarDataAlta(InternacaoResposta internacao, LocalDate dataAlta) {
        if (dataAlta == null || dataAlta.isBefore(internacao.dataEntrada()) || dataAlta.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Alta deve ocorrer entre a entrada e hoje.");
        }
    }

    private void bloquearOperacoesDeInternacao() {
        jdbc.queryForObject("SELECT id FROM hospital_lock WHERE id = 1 FOR UPDATE", Integer.class);
    }

    private InternacaoResposta obter(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identificador da internação é obrigatório.");
        }
        return jdbc.query("SELECT * FROM internacoes WHERE id = ?", this::mapearResposta, id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Internação não encontrada."));
    }

    private InternacaoResposta mapearResposta(ResultSet rs, int linha) throws SQLException {
        return new InternacaoResposta(rs.getString("id"), rs.getString("paciente_id"),
                rs.getString("medico_responsavel_id"), rs.getString("quarto_id"),
                rs.getDate("data_entrada").toLocalDate(), data(rs, "data_prevista_alta"),
                data(rs, "data_efetiva_alta"), rs.getString("observacoes"),
                SituacaoInternacao.valueOf(rs.getString("situacao")));
    }

    private LocalDate data(ResultSet rs, String coluna) throws SQLException {
        java.sql.Date data = rs.getDate(coluna);
        return data == null ? null : data.toLocalDate();
    }
}
