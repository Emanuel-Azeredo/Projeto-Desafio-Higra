package br.senai.ayrtonsenna.saudebomba.banco;

import br.senai.ayrtonsenna.saudebomba.dominio.Alerta;
import br.senai.ayrtonsenna.saudebomba.dominio.EventoFalha;
import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Leitura;
import br.senai.ayrtonsenna.saudebomba.dominio.Ocorrencia;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * INFRAESTRUTURA – todo o acesso ao banco H2, com SQL escrito à mão.
 * As tabelas estão em schema.sql. Para entender o sistema, basta saber o que cada método faz.
 *
 * (Usa JdbcTemplate, do Spring. As expressões "(rs, n) -> ..." são lambdas:
 * dizem como transformar cada linha do resultado do SELECT num objeto Java.)
 */
@Repository
public class BancoDeDados {

    private static final int TAMANHO_LOTE = 2000;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public BancoDeDados(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    // ===================== Gravação =====================

    /** Substitui as leituras (e os eventos, se vieram) de uma bomba e grava o resultado. Tudo ou nada. */
    @Transactional
    public void salvarImportacao(String maquina, List<Leitura> leituras, List<EventoFalha> eventos,
                                 List<HoraAnalisada> horas, List<Alerta> alertas, List<Ocorrencia> ocorrencias) {
        jdbc.update("DELETE FROM leitura WHERE maquina = ?", maquina);
        StringBuilder colunas = new StringBuilder("maquina, data_hora, alarme");
        StringBuilder interrogacoes = new StringBuilder("?, ?, ?");
        for (Sinal sinal : Sinal.values()) {
            colunas.append(", ").append(sinal.colunaBanco());
            interrogacoes.append(", ?");
        }
        String sql = "INSERT INTO leitura (" + colunas + ") VALUES (" + interrogacoes + ")";
        List<Object[]> lote = new ArrayList<>();
        for (Leitura l : leituras) {
            List<Object> valores = new ArrayList<>(List.of(l.getMaquina(), l.getDataHora(), l.isAlarme()));
            for (Sinal sinal : Sinal.values()) {
                valores.add(l.getValor(sinal));
            }
            lote.add(valores.toArray());
            if (lote.size() == TAMANHO_LOTE) {
                jdbc.batchUpdate(sql, lote);
                lote.clear();
            }
        }
        jdbc.batchUpdate(sql, lote);

        if (!eventos.isEmpty()) {
            jdbc.update("DELETE FROM evento WHERE maquina = ?", maquina);
            for (EventoFalha e : eventos) {
                jdbc.update("INSERT INTO evento (maquina, codigo, tipo, inicio, fim, alarme) VALUES (?, ?, ?, ?, ?, ?)",
                        maquina, e.getCodigo(), e.getTipo(), e.getInicio(), e.getFim(), e.getAlarme());
            }
        }
        salvarResultado(maquina, horas, alertas, ocorrencias);
    }

    /** Apaga o resultado anterior da bomba e grava o novo: histórico de notas, alertas e ocorrências. */
    @Transactional
    public void salvarResultado(String maquina, List<HoraAnalisada> horas, List<Alerta> alertas,
                                List<Ocorrencia> ocorrencias) {
        jdbc.update("DELETE FROM resultado_hora WHERE maquina = ?", maquina);
        jdbc.update("DELETE FROM alerta WHERE maquina = ?", maquina);
        jdbc.update("DELETE FROM ocorrencia WHERE maquina = ?", maquina);

        List<Object[]> linhas = new ArrayList<>();
        for (HoraAnalisada h : horas) {
            linhas.add(new Object[]{maquina, h.getInicio(), h.getStatus().name(), h.getNota(),
                    String.join(",", h.getRegrasAtivas()), h.getMensagem(), paraJson(h)});
        }
        jdbc.batchUpdate("INSERT INTO resultado_hora (maquina, inicio, status, nota, regras_ativas, mensagem, detalhe_json) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)", linhas);
        for (Alerta a : alertas) {
            jdbc.update("INSERT INTO alerta (maquina, codigo_regra, nome_regra, desconto, mensagem, inicio_condicao, "
                    + "disparo, encerramento, motivo) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", maquina, a.getCodigoRegra(),
                    a.getNomeRegra(), a.getDesconto(), a.getMensagem(), a.getInicioCondicao(), a.getDisparo(),
                    a.getEncerramento(), a.getMotivo());
        }
        for (Ocorrencia o : ocorrencias) {
            jdbc.update("INSERT INTO ocorrencia (maquina, tipo, sinal, inicio, fim, descricao) VALUES (?, ?, ?, ?, ?, ?)",
                    maquina, o.getTipo().name(), o.getSinal() == null ? null : o.getSinal().name(), o.getInicio(),
                    o.getFim(), o.getDescricao());
        }
    }

    private String paraJson(Object objeto) {
        try {
            return json.writeValueAsString(objeto);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Não foi possível converter para JSON", e);
        }
    }

    // ===================== Consultas =====================

    public List<String> maquinas() {
        return jdbc.queryForList("SELECT DISTINCT maquina FROM leitura ORDER BY maquina", String.class);
    }

    public List<Leitura> leituras(String maquina) {
        return jdbc.query("SELECT * FROM leitura WHERE maquina = ? ORDER BY data_hora", (rs, n) -> {
            Map<Sinal, Double> valores = new HashMap<>();
            for (Sinal sinal : Sinal.values()) {
                valores.put(sinal, rs.getObject(sinal.colunaBanco(), Double.class));
            }
            return new Leitura(rs.getString("maquina"), rs.getObject("data_hora", LocalDateTime.class), valores,
                    rs.getBoolean("alarme"));
        }, maquina);
    }

    /** Histórico hora a hora já em JSON (como foi gravado), pronto para a tela. */
    public String horasJson(String maquina) {
        List<String> horas = jdbc.queryForList(
                "SELECT detalhe_json FROM resultado_hora WHERE maquina = ? ORDER BY inicio", String.class, maquina);
        return "[" + String.join(",", horas) + "]";
    }

    /**
     * Nota de cada dia, calculada pelo próprio banco a partir do histórico por hora.
     * AVG ignora as horas sem nota (bomba desligada ou sem dados).
     */
    public List<Map<String, Object>> dias(String maquina) {
        String sql = "SELECT CAST(inicio AS DATE) AS dia, "
                + "ROUND(AVG(CAST(nota AS DOUBLE PRECISION)), 1) AS media, "
                + "MIN(nota) AS minima, "
                + "SUM(CASE WHEN status = 'OPERANDO' THEN 1 ELSE 0 END) AS horas_operando, "
                + "SUM(CASE WHEN status = 'DESLIGADA' THEN 1 ELSE 0 END) AS horas_desligada, "
                + "SUM(CASE WHEN status = 'SEM_DADOS' THEN 1 ELSE 0 END) AS horas_sem_dados "
                + "FROM resultado_hora WHERE maquina = ? GROUP BY CAST(inicio AS DATE) ORDER BY dia";
        return jdbc.query(sql, (rs, n) -> {
            Map<String, Object> dia = new LinkedHashMap<>();
            dia.put("dia", rs.getObject("dia", LocalDate.class));
            dia.put("media", rs.getObject("media", Double.class));
            dia.put("minima", rs.getObject("minima", Integer.class));
            dia.put("horasOperando", rs.getInt("horas_operando"));
            dia.put("horasDesligada", rs.getInt("horas_desligada"));
            dia.put("horasSemDados", rs.getInt("horas_sem_dados"));
            return dia;
        }, maquina);
    }

    public List<Alerta> alertas(String maquina) {
        return jdbc.query("SELECT * FROM alerta WHERE maquina = ? ORDER BY disparo", (rs, n) ->
                new Alerta(rs.getString("maquina"), rs.getString("codigo_regra"), rs.getString("nome_regra"),
                        rs.getInt("desconto"), rs.getString("mensagem"),
                        rs.getObject("inicio_condicao", LocalDateTime.class), rs.getObject("disparo", LocalDateTime.class),
                        rs.getObject("encerramento", LocalDateTime.class), rs.getString("motivo")), maquina);
    }

    public List<Ocorrencia> ocorrencias(String maquina) {
        return jdbc.query("SELECT * FROM ocorrencia WHERE maquina = ? ORDER BY inicio", (rs, n) -> {
            String sinal = rs.getString("sinal");
            return new Ocorrencia(Ocorrencia.Tipo.valueOf(rs.getString("tipo")), sinal == null ? null : Sinal.valueOf(sinal),
                    rs.getObject("inicio", LocalDateTime.class), rs.getObject("fim", LocalDateTime.class),
                    rs.getString("descricao"));
        }, maquina);
    }

    public List<EventoFalha> eventos(String maquina) {
        return jdbc.query("SELECT * FROM evento WHERE maquina = ? ORDER BY alarme", (rs, n) ->
                new EventoFalha(rs.getString("maquina"), rs.getString("codigo"), rs.getString("tipo"),
                        rs.getObject("inicio", LocalDateTime.class), rs.getObject("fim", LocalDateTime.class),
                        rs.getObject("alarme", LocalDateTime.class)), maquina);
    }
}
