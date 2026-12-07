package com.example.TrabalhoSH.api.atendimento;

import com.example.TrabalhoSH.service.AtendimentoIntegradoService;
import com.example.TrabalhoSH.service.IndicadorProfissionalService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/atendimentos")
public class AtendimentoController {
    private final AtendimentoIntegradoService atendimentos;
    private final IndicadorProfissionalService profissionais;

    public AtendimentoController(AtendimentoIntegradoService atendimentos, IndicadorProfissionalService profissionais) {
        this.atendimentos = atendimentos;
        this.profissionais = profissionais;
    }

    @GetMapping
    public List<AtendimentoResumo> listar(@RequestParam(required = false) String pacienteId,
            @RequestParam(required = false) String medicoResponsavelId,
            @RequestParam(required = false) String situacao,
            @RequestParam(required = false) String modalidade) {
        return atendimentos.listar(pacienteId, medicoResponsavelId, situacao, modalidade);
    }

    @GetMapping("/indicadores/por-modalidade")
    public List<QuantidadeModalidadeIntegrada> porModalidade(@RequestParam(required = false) String situacao) {
        return atendimentos.contarPorModalidade(situacao);
    }

    @GetMapping("/indicadores/por-profissional")
    public List<QuantidadeProfissional> porProfissional() {
        return profissionais.contarAtendimentosPorProfissional();
    }
}
