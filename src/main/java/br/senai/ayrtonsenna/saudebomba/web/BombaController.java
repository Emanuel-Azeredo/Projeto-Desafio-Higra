package br.senai.ayrtonsenna.saudebomba.web;

import br.senai.ayrtonsenna.saudebomba.SaudeBombaApplication;
import br.senai.ayrtonsenna.saudebomba.banco.BancoDeDados;
import br.senai.ayrtonsenna.saudebomba.dominio.Alerta;
import br.senai.ayrtonsenna.saudebomba.dominio.EventoFalha;
import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Leitura;
import br.senai.ayrtonsenna.saudebomba.dominio.Ocorrencia;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;
import br.senai.ayrtonsenna.saudebomba.importacao.ImportadorPlanilha;
import br.senai.ayrtonsenna.saudebomba.regras.MotorDeRegras;
import br.senai.ayrtonsenna.saudebomba.regras.Regra;
import br.senai.ayrtonsenna.saudebomba.tratamentos.Tratamentos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * INFRAESTRUTURA – a API REST que a tela usa (todas as rotas começam com /api).
 *
 * POST /api/importacoes                    importa .xlsx ou .csv (campo "arquivo") e já roda as regras
 * GET  /api/bombas                         bombas importadas
 * GET  /api/bombas/{maquina}/horas         histórico hora a hora (nota, médias e estado de cada regra)
 * GET  /api/bombas/{maquina}/dias          nota de cada dia
 * GET  /api/bombas/{maquina}/alertas       alertas gerados
 * GET  /api/bombas/{maquina}/ocorrencias   sensor travado, sem dados, paradas
 * GET  /api/bombas/{maquina}/confronto     avisos x alarme da HIGRA (os números do template)
 * POST /api/bombas/{maquina}/reprocessar   roda as regras de novo (depois de mudar o application.properties)
 * GET  /api/regras                         regras em uso
 * GET  /api/configuracao                   números em uso e lista de sinais
 */
@RestController
@RequestMapping("/api")
public class BombaController {

    private static final Logger LOG = LoggerFactory.getLogger(BombaController.class);

    private final ImportadorPlanilha importador;
    private final Tratamentos tratamentos;
    private final MotorDeRegras motor;
    private final BancoDeDados banco;
    private final SaudeBombaApplication.Configuracao configuracao;

    public BombaController(ImportadorPlanilha importador, Tratamentos tratamentos, MotorDeRegras motor,
                           BancoDeDados banco, SaudeBombaApplication.Configuracao configuracao) {
        this.importador = importador;
        this.tratamentos = tratamentos;
        this.motor = motor;
        this.banco = banco;
        this.configuracao = configuracao;
    }

    // ===================== Importação e análise =====================

    @PostMapping(value = "/importacoes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> importar(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        long inicio = System.currentTimeMillis();
        if (arquivo.isEmpty()) {
            throw new ImportadorPlanilha.ErroImportacao("O arquivo enviado está vazio.");
        }
        ImportadorPlanilha.Dados dados;
        try (InputStream conteudo = arquivo.getInputStream()) {
            dados = importador.ler(arquivo.getOriginalFilename(), conteudo);
        }

        // separa as leituras por bomba (normalmente a planilha tem uma só)
        Map<String, List<Leitura>> porMaquina = new LinkedHashMap<>();
        for (Leitura leitura : dados.leituras()) {
            porMaquina.computeIfAbsent(leitura.getMaquina(), m -> new ArrayList<>()).add(leitura);
        }
        for (Map.Entry<String, List<Leitura>> bomba : porMaquina.entrySet()) {
            String maquina = bomba.getKey();
            List<Leitura> leituras = bomba.getValue();
            leituras.sort(Comparator.comparing(Leitura::getDataHora));
            List<EventoFalha> eventos = dados.eventos().stream().filter(e -> e.getMaquina().equals(maquina)).toList();

            // As 3 etapas da análise: tratamentos → janela de 1 hora → regras e nota
            List<Ocorrencia> ocorrencias = tratamentos.ocorrencias(leituras);
            List<HoraAnalisada> horas = tratamentos.agruparPorHora(leituras, ocorrencias);
            List<Alerta> alertas = motor.aplicar(maquina, horas);

            banco.salvarImportacao(maquina, leituras, eventos, horas, alertas, ocorrencias);
        }

        Map<String, Object> resumo = new LinkedHashMap<>();
        resumo.put("arquivo", arquivo.getOriginalFilename());
        resumo.put("maquinas", new ArrayList<>(porMaquina.keySet()));
        resumo.put("leituras", dados.leituras().size());
        resumo.put("eventos", dados.eventos().size());
        resumo.put("avisos", dados.avisos());
        resumo.put("duracaoMs", System.currentTimeMillis() - inicio);
        return resumo;
    }

    @PostMapping("/bombas/{maquina}/reprocessar")
    public Map<String, Object> reprocessar(@PathVariable String maquina) {
        List<Leitura> leituras = banco.leituras(maquina);
        if (leituras.isEmpty()) {
            throw new IllegalArgumentException("Nenhum dado importado para a bomba \"" + maquina + "\".");
        }
        List<Ocorrencia> ocorrencias = tratamentos.ocorrencias(leituras);
        List<HoraAnalisada> horas = tratamentos.agruparPorHora(leituras, ocorrencias);
        List<Alerta> alertas = motor.aplicar(maquina, horas);
        banco.salvarResultado(maquina, horas, alertas, ocorrencias);
        return Map.of("maquina", maquina, "horas", horas.size(), "alertas", alertas.size());
    }

    // ===================== Consultas =====================

    @GetMapping("/bombas")
    public List<String> bombas() {
        return banco.maquinas();
    }

    @GetMapping(value = "/bombas/{maquina}/horas", produces = MediaType.APPLICATION_JSON_VALUE)
    public String horas(@PathVariable String maquina) {
        return banco.horasJson(maquina);
    }

    @GetMapping("/bombas/{maquina}/dias")
    public List<Map<String, Object>> dias(@PathVariable String maquina) {
        return banco.dias(maquina);
    }

    @GetMapping("/bombas/{maquina}/alertas")
    public List<Alerta> alertas(@PathVariable String maquina) {
        return banco.alertas(maquina);
    }

    @GetMapping("/bombas/{maquina}/ocorrencias")
    public List<Ocorrencia> ocorrencias(@PathVariable String maquina) {
        return banco.ocorrencias(maquina);
    }

    /** Os números do resumo do template: eventos pegos antes do alarme, antecedência média e avisos falsos. */
    @GetMapping("/bombas/{maquina}/confronto")
    public Map<String, Object> confronto(@PathVariable String maquina) {
        List<EventoFalha> eventos = banco.eventos(maquina);
        List<Alerta> alertas = banco.alertas(maquina);
        int pegos = 0;
        long somaMinutos = 0;
        for (EventoFalha evento : eventos) {
            evento.confrontar(alertas);
            if (evento.isPegoAntesDoAlarme()) {
                pegos++;
                somaMinutos += evento.getAntecedenciaMinutos();
            }
        }
        List<Alerta> falsos = new ArrayList<>();
        for (Alerta alerta : alertas) {
            if (alerta.isFalso(eventos)) {
                falsos.add(alerta);
            }
        }
        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("eventos", eventos);
        resultado.put("eventosPegosAntes", pegos);
        resultado.put("totalEventos", eventos.size());
        resultado.put("antecedenciaMediaMinutos", pegos == 0 ? null : Math.round((double) somaMinutos / pegos));
        resultado.put("avisosFalsos", falsos);
        resultado.put("numeroRegras", motor.getRegras().size());
        return resultado;
    }

    @GetMapping("/regras")
    public List<Regra> regras() {
        return motor.getRegras();
    }

    @GetMapping("/configuracao")
    public Map<String, Object> configuracao() {
        List<Map<String, String>> sinais = new ArrayList<>();
        for (Sinal s : Sinal.values()) {
            sinais.add(Map.of("codigo", s.name(), "nome", s.nome(), "unidade", s.unidade()));
        }
        return Map.of("numeros", configuracao, "sinais", sinais);
    }

    // ===================== Erros: viram uma mensagem que a tela mostra =====================

    @ExceptionHandler({ImportadorPlanilha.ErroImportacao.class, IllegalArgumentException.class})
    public ResponseEntity<Map<String, String>> dadosInvalidos(RuntimeException erro) {
        return ResponseEntity.badRequest().body(Map.of("mensagem", String.valueOf(erro.getMessage())));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> inesperado(Exception erro) {
        LOG.error("Erro inesperado", erro);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("mensagem", "Erro inesperado: " + erro.getMessage()));
    }
}
