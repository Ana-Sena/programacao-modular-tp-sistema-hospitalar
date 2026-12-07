package com.example.TrabalhoSH.api.cirurgia;

import com.example.TrabalhoSH.service.ProcedimentoCirurgicoService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/salas-cirurgicas")
public class SalaCirurgicaController {
    private final ProcedimentoCirurgicoService service;
    public SalaCirurgicaController(ProcedimentoCirurgicoService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SalaResposta cadastrar(@RequestBody CadastroSala entrada) {
        return SalaResposta.de(service.cadastrarSalaPorDados(entrada));
    }

    @GetMapping
    public List<SalaResposta> listar() {
        return service.listarSalas().stream().map(SalaResposta::de).toList();
    }
}
