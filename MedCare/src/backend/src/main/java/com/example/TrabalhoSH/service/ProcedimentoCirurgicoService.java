
package com.example.TrabalhoSH.service;

import com.example.TrabalhoSH.dominio.cirurgia.SalaCirurgica;
import com.example.TrabalhoSH.api.cirurgia.*;
import com.example.TrabalhoSH.enums.SituacaoProcedimento;
import com.example.TrabalhoSH.model.ProcedimentoCirurgico;
import com.example.TrabalhoSH.api.paciente.PacienteService;
import com.example.TrabalhoSH.model.Cirurgiao;
import com.example.TrabalhoSH.model.ProfissionalSaude;
import com.example.TrabalhoSH.dominio.paciente.Paciente;

import java.time.LocalDateTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProcedimentoCirurgicoService {

    private final JdbcTemplate jdbc;

    private final ControleAgenda agenda;
    private final PacienteService pacientes;
    private final ProfissionalSaudeService profissionais;

    public ProcedimentoCirurgicoService(
            PacienteService pacientes,
            ProfissionalSaudeService profissionais, JdbcTemplate jdbc) {

        this.jdbc = jdbc;

        this.agenda = new ControleAgenda(jdbc);
        this.pacientes = pacientes;
        this.profissionais = profissionais;
    }

    @Transactional
    public SalaCirurgica cadastrarSalaPorDados(CadastroSala entrada) {
        if (entrada == null || entrada.andar() == null) {
            throw new IllegalArgumentException("Informe os dados da sala, incluindo o andar.");
        }
        return cadastrarSala(new SalaCirurgica(entrada.id(), entrada.numero(), entrada.andar()));
    }

    @Transactional
    public ProcedimentoCirurgico cadastrar(CadastroProcedimento entrada) {
        return agenda.executar(() -> {
            if (entrada == null || entrada.id() == null) {
                throw new IllegalArgumentException("Identificador do procedimento é obrigatório.");
            }
            obrigatorio(entrada.pacienteId(), "Paciente");
            obrigatorio(entrada.cirurgiaoId(), "Cirurgião");
            obrigatorio(entrada.salaId(), "Sala");
            var paciente = pacientes.obter(entrada.pacienteId());
            var profissional = profissionais.obter(entrada.cirurgiaoId());
            profissionais.validarHabilitacaoCirurgica(profissional);
            var sala = obterSala(entrada.salaId());
            // O cliente não fornece estado nem datas efetivas. Todas as validações
            // e a gravação continuam dentro do bloqueio transacional da agenda.
            return reservarSalaProtegida(new ProcedimentoCirurgico(entrada.id(), paciente,
                    (Cirurgiao) profissional, entrada.descricao(), entrada.tipo(),
                    entrada.observacoesPreOperatorias(), entrada.observacoesPosOperatorias(),
                    entrada.dataHoraPrevista(), null, null, sala, entrada.dataHoraFimPrevista()));
        });
    }

    @Transactional
    public ProcedimentoCirurgico alterarSituacao(int id, AlteracaoSituacaoProcedimento entrada) {
        if (entrada == null || entrada.situacao() == null) {
            throw new IllegalArgumentException("Situação é obrigatória.");
        }
        final SituacaoProcedimento destino;
        try {
            destino = SituacaoProcedimento.valueOf(entrada.situacao());
        } catch (IllegalArgumentException erro) {
            throw new IllegalArgumentException("Situação de procedimento inválida.");
        }
        return agenda.executar(() -> {
            // Mesmo a tentativa de retornar a AGENDADO verifica a existência sob o bloqueio.
            obterProcedimento(id);
            return switch (destino) {
                case EM_ANDAMENTO -> iniciarProtegido(id);
                case CONCLUIDO -> concluirProtegido(id);
                case CANCELADO -> cancelarProtegido(id);
                case AGENDADO -> throw new IllegalStateException("Não é permitido reagendar o procedimento.");
            };
        });
    }

    private static void obrigatorio(String valor, String campo) {
        if (valor == null || valor.isBlank()) throw new IllegalArgumentException(campo + " é obrigatório.");
    }

    private SalaCirurgica obterSala(String id) {
        return jdbc.query("SELECT * FROM salas_cirurgicas WHERE id = ?",
                (rs, linha) -> new SalaCirurgica(rs.getString("id"), rs.getString("numero"), rs.getInt("andar")),
                id).stream().findFirst().orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Sala cirúrgica não encontrada."));
    }

    /**
     * Cadastra uma sala cirúrgica.
     */
    @Transactional
    public SalaCirurgica cadastrarSala(
            SalaCirurgica sala) {

        if (sala == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A sala cirúrgica é obrigatória.");
        }

        try {
            jdbc.update("INSERT INTO salas_cirurgicas (id, numero, andar) VALUES (?, ?, ?)",
                    sala.getId(), sala.getNumero(), sala.getAndar());
        } catch (DuplicateKeyException erro) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Já existe uma sala com esse identificador.", erro);
        }

        return sala;
    }

    /**
     * Lista as salas cirúrgicas cadastradas.
     */
    @Transactional(readOnly = true)
    public List<SalaCirurgica> listarSalas() {
        return List.copyOf(jdbc.query("SELECT * FROM salas_cirurgicas ORDER BY ordem_cadastro",
                (rs, linha) -> new SalaCirurgica(rs.getString("id"), rs.getString("numero"), rs.getInt("andar"))));
    }

    /**
     * Lista os procedimentos cirúrgicos cadastrados.
     */
    @Transactional(readOnly = true)
    public List<ProcedimentoCirurgico> listarProcedimentos() {
        return List.copyOf(jdbc.query("SELECT * FROM procedimentos_cirurgicos ORDER BY ordem_cadastro", this::mapear));
    }

    /**
     * Reserva uma sala para um procedimento cirúrgico.
     */
    @Transactional
    public ProcedimentoCirurgico reservarSala(ProcedimentoCirurgico procedimento) {
        return agenda.executar(() -> reservarSalaProtegida(procedimento));
    }

    private ProcedimentoCirurgico reservarSalaProtegida(ProcedimentoCirurgico procedimento) {
        if (procedimento == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O procedimento cirúrgico é obrigatório.");
        }

        if (procedimento.getId() <= 0) throw new IllegalArgumentException("Identificador deve ser um inteiro positivo.");
        obrigatorio(procedimento.getDescricao(), "Descrição");
        obrigatorio(procedimento.getTipo(), "Tipo");
        if (procedimento.getSituacao() != SituacaoProcedimento.AGENDADO
                || procedimento.getDataHoraInicio() != null || procedimento.getDataHoraFim() != null) {
            throw new IllegalArgumentException("Cadastro exige situação AGENDADO e datas efetivas vazias.");
        }

        // Verifica se paciente e cirurgião foram informados.
        if (procedimento.getPaciente() == null
                || procedimento.getCirurgiao() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Paciente e cirurgião são obrigatórios.");
        }

        // Busca o paciente cadastrado.
        Paciente paciente = pacientes.obter(
                procedimento.getPaciente().getId());

        // Busca o profissional cadastrado.
        ProfissionalSaude profissional = profissionais.obter(
                procedimento.getCirurgiao().getId());

        // Garante que o profissional esteja habilitado para cirurgia.
        profissionais.validarHabilitacaoCirurgica(profissional);

        // Converte para Cirurgiao após validar a habilitação.
        Cirurgiao cirurgiao = (Cirurgiao) profissional;

        SalaCirurgica salaSolicitada = procedimento.getSalaCirurgica();

        if (salaSolicitada == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "É necessário informar uma sala cirúrgica.");
        }

        SalaCirurgica salaCadastrada = jdbc.query("SELECT * FROM salas_cirurgicas WHERE id = ?",
                (rs, linha) -> new SalaCirurgica(rs.getString("id"), rs.getString("numero"), rs.getInt("andar")),
                salaSolicitada.getId()).stream().findFirst().orElse(null);

        if (salaCadastrada == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Sala cirúrgica não encontrada.");
        }

        LocalDateTime inicio = procedimento.getDataHoraPrevista();
        LocalDateTime fim = procedimento.getDataHoraFimPrevista();

        if (inicio == null || fim == null || !inicio.isBefore(fim)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Os horários do procedimento são inválidos.");
        }

        if (jdbc.queryForObject("SELECT COUNT(*) FROM procedimentos_cirurgicos WHERE id = ?",
                Integer.class, procedimento.getId()) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Já existe um procedimento com esse identificador.");
        }

        if (procedimento.getSituacao() != SituacaoProcedimento.CANCELADO) {
            agenda.validar(null, paciente.getId(), cirurgiao.getId(), salaCadastrada.getId(), inicio, fim);
        }

        procedimento.setSalaCirurgica(salaCadastrada);
        procedimento.setPaciente(paciente);
        procedimento.setCirurgiao(cirurgiao);

        try {
            jdbc.update("""
                    INSERT INTO procedimentos_cirurgicos (id, paciente_id, cirurgiao_id, sala_id,
                        descricao, tipo, observacoes_pre, observacoes_pos, inicio_previsto, fim_previsto,
                        inicio_efetivo, fim_efetivo, situacao)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, procedimento.getId(), paciente.getId(), cirurgiao.getId(), salaCadastrada.getId(),
                    procedimento.getDescricao(), procedimento.getTipo(), procedimento.getObservacoesPreOperatorias(),
                    procedimento.getObservacoesPosOperatorias(), inicio, fim, procedimento.getDataHoraInicio(),
                    procedimento.getDataHoraFim(), procedimento.getSituacao().name());
        } catch (DuplicateKeyException erro) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Já existe um procedimento com esse identificador.", erro);
        }

        return procedimento;
    }

    @Transactional
    public ProcedimentoCirurgico iniciarProcedimento(int id) {
        return agenda.executar(() -> iniciarProtegido(id));
    }

    private ProcedimentoCirurgico iniciarProtegido(int id) {
        var procedimento = obterProcedimento(id);
        procedimento.iniciarProcedimento();
        salvarSituacao(procedimento);
        return procedimento;
    }

    @Transactional
    public ProcedimentoCirurgico concluirProcedimento(int id) {
        return agenda.executar(() -> concluirProtegido(id));
    }

    private ProcedimentoCirurgico concluirProtegido(int id) {
        var procedimento = obterProcedimento(id);
        procedimento.concluirProcedimento();
        salvarSituacao(procedimento);
        return procedimento;
    }

    @Transactional
    public ProcedimentoCirurgico cancelarProcedimento(int id) {
        return agenda.executar(() -> cancelarProtegido(id));
    }

    private ProcedimentoCirurgico cancelarProtegido(int id) {
        var procedimento = obterProcedimento(id);
        procedimento.cancelarProcedimento();
        salvarSituacao(procedimento);
        return procedimento;
    }

    @Transactional(readOnly = true)
    public ProcedimentoCirurgico obterProcedimento(int id) {
        if (id <= 0) throw new IllegalArgumentException("Identificador deve ser um inteiro positivo.");
        return jdbc.query("SELECT * FROM procedimentos_cirurgicos WHERE id = ?", this::mapear, id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Procedimento cirúrgico não encontrado."));
    }

    private void salvarSituacao(ProcedimentoCirurgico procedimento) {
        if (procedimento.getSituacao() != SituacaoProcedimento.CANCELADO) {
            agenda.validar(new ControleAgenda.Referencia(ControleAgenda.Modulo.CIRURGIA,
                    Integer.toString(procedimento.getId())), procedimento.getPaciente().getId(),
                    procedimento.getCirurgiao().getId(), procedimento.getSalaCirurgica().getId(),
                    procedimento.getDataHoraPrevista(), procedimento.getDataHoraFimPrevista());
        }
        // O domínio já validou a transição; um único UPDATE grava situação e datas efetivas.
        jdbc.update("""
                UPDATE procedimentos_cirurgicos SET situacao = ?, inicio_efetivo = ?, fim_efetivo = ? WHERE id = ?
                """, procedimento.getSituacao().name(), procedimento.getDataHoraInicio(),
                procedimento.getDataHoraFim(), procedimento.getId());
    }

    private ProcedimentoCirurgico mapear(ResultSet rs, int linha) throws SQLException {
        var paciente = pacientes.obter(rs.getString("paciente_id"));
        var profissional = profissionais.obter(rs.getString("cirurgiao_id"));
        profissionais.validarHabilitacaoCirurgica(profissional);
        var sala = jdbc.query("SELECT * FROM salas_cirurgicas WHERE id = ?",
                (s, indice) -> new SalaCirurgica(s.getString("id"), s.getString("numero"), s.getInt("andar")),
                rs.getString("sala_id")).stream().findFirst().orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Sala cirúrgica não encontrada."));
        return ProcedimentoCirurgico.reconstituir(rs.getInt("id"), paciente, (Cirurgiao) profissional,
                rs.getString("descricao"), rs.getString("tipo"), rs.getString("observacoes_pre"),
                rs.getString("observacoes_pos"), rs.getObject("inicio_previsto", LocalDateTime.class),
                rs.getObject("inicio_efetivo", LocalDateTime.class), rs.getObject("fim_efetivo", LocalDateTime.class),
                sala, rs.getObject("fim_previsto", LocalDateTime.class),
                SituacaoProcedimento.valueOf(rs.getString("situacao")));
    }

}
