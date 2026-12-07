package com.example.TrabalhoSH.api.hospital;

import com.example.TrabalhoSH.api.internacao.InternacaoController;
import com.example.TrabalhoSH.api.atendimento.AtendimentoController;
import com.example.TrabalhoSH.api.cirurgia.ProcedimentoCirurgicoController;
import com.example.TrabalhoSH.api.cirurgia.SalaCirurgicaController;
import com.example.TrabalhoSH.controller.ProfissionalSaudeController;
import com.example.TrabalhoSH.api.paciente.PacienteController;
import com.example.TrabalhoSH.api.quarto.QuartoController;
import com.example.TrabalhoSH.exception.ProfissionalIncompativelException;
import org.springframework.dao.DataAccessException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/** Tratamento dos módulos hospitalares; consultas possuem advice separado. */
@RestControllerAdvice(assignableTypes = {PacienteController.class, InternacaoController.class, QuartoController.class, ProfissionalSaudeController.class, ProcedimentoCirurgicoController.class, SalaCirurgicaController.class, AtendimentoController.class})
public class HospitalErros {

    public record Erro(String mensagem) { }

    @ExceptionHandler(ProfissionalIncompativelException.class)
    public ResponseEntity<Erro> profissionalIncompativel(ProfissionalIncompativelException erro) {
        return ResponseEntity.badRequest().body(new Erro(erro.getMessage()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Erro> tipoInvalido(MethodArgumentTypeMismatchException erro) {
        return ResponseEntity.badRequest().body(new Erro("Identificador ou parâmetro inválido."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Erro> falhaPersistencia(DataAccessException erro) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new Erro("Não foi possível concluir a operação no banco de dados."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Erro> entradaInvalida(IllegalArgumentException erro) {
        return ResponseEntity.badRequest().body(new Erro(erro.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Erro> conflito(IllegalStateException erro) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new Erro(erro.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Erro> naoEncontrado(ResponseStatusException erro) {
        return ResponseEntity.status(erro.getStatusCode()).body(new Erro(erro.getReason()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Erro> jsonInvalido(HttpMessageNotReadableException erro) {
        return ResponseEntity.badRequest().body(new Erro(
                "JSON inválido. Confira os campos e tipos, datas AAAA-MM-DD e valores dos enums."));
    }
}
