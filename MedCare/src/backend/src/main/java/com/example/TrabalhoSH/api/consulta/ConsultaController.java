package com.example.TrabalhoSH.api.consulta;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/consultas")
public class ConsultaController {

    private final ConsultaService service;

    public ConsultaController(ConsultaService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ConsultaResposta> cadastrar(@RequestBody CadastroConsulta entrada) {
        ConsultaResposta resposta = service.cadastrar(entrada);
        URI local = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(resposta.id()).toUri();
        return ResponseEntity.created(local).body(resposta);
    }

    @GetMapping
    public List<ConsultaResposta> listar(
            @RequestParam(required = false) String pacienteId,
            @RequestParam(required = false) String medicoResponsavelId,
            @RequestParam(required = false) String situacao) {
        return service.listar(pacienteId, medicoResponsavelId, situacao);
    }

    @GetMapping("/emergencias")
    public List<ConsultaResposta> listarEmergencias(
            @RequestParam(required = false) String pacienteId,
            @RequestParam(required = false) String medicoResponsavelId,
            @RequestParam(required = false) String situacao) {
        return service.listarEmergencias(pacienteId, medicoResponsavelId, situacao);
    }

    @GetMapping("/indicadores/realizadas")
    public ConsultasRealizadasResposta contarRealizadas(
            @RequestParam(required = false) String dataInicial,
            @RequestParam(required = false) String dataFinal) {
        return service.contarRealizadas(lerData(dataInicial), lerData(dataFinal));
    }

    @GetMapping("/indicadores/por-modalidade")
    public List<QuantidadeModalidadeResposta> contarPorModalidade(
            @RequestParam(required = false) String situacao) {
        return service.contarPorModalidade(situacao);
    }

    private static LocalDate lerData(String valor) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("Data inicial e data final são obrigatórias (AAAA-MM-DD).");
        }
        try {
            return LocalDate.parse(valor);
        } catch (DateTimeParseException erro) {
            throw new IllegalArgumentException("Data inválida. Utilize AAAA-MM-DD.");
        }
    }

    @GetMapping("/{id}")
    public ConsultaResposta buscar(@PathVariable String id) {
        return service.buscar(id);
    }

    @PatchMapping("/{id}/situacao")
    public ConsultaResposta alterarSituacao(@PathVariable String id, @RequestBody AlteracaoSituacao entrada) {
        return service.alterarSituacao(id, entrada);
    }
}
