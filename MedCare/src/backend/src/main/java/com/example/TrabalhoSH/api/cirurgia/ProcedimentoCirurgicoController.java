package com.example.TrabalhoSH.api.cirurgia;

import com.example.TrabalhoSH.service.ProcedimentoCirurgicoService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/procedimentos-cirurgicos")
public class ProcedimentoCirurgicoController {
    private final ProcedimentoCirurgicoService service;
    public ProcedimentoCirurgicoController(ProcedimentoCirurgicoService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<ProcedimentoResposta> cadastrar(@RequestBody CadastroProcedimento entrada) {
        var resposta = ProcedimentoResposta.de(service.cadastrar(entrada));
        var local = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(resposta.id()).toUri();
        return ResponseEntity.created(local).body(resposta);
    }

    @GetMapping
    public List<ProcedimentoResposta> listar() {
        return service.listarProcedimentos().stream().map(ProcedimentoResposta::de).toList();
    }

    @GetMapping("/{id}")
    public ProcedimentoResposta buscar(@PathVariable int id) {
        return ProcedimentoResposta.de(service.obterProcedimento(id));
    }

    @PatchMapping("/{id}/situacao")
    public ProcedimentoResposta alterarSituacao(@PathVariable int id,
            @RequestBody AlteracaoSituacaoProcedimento entrada) {
        return ProcedimentoResposta.de(service.alterarSituacao(id, entrada));
    }
}
