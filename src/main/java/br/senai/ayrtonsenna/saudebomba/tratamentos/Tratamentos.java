package br.senai.ayrtonsenna.saudebomba.tratamentos;

import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Leitura;
import br.senai.ayrtonsenna.saudebomba.dominio.Ocorrencia;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Prepara os dados antes das regras e trata as situações que enganam:
 * bomba desligada, sensor travado e falha de comunicação.
 *
 * As listas de leituras recebidas aqui precisam estar em ordem de data e hora.
 */
public class Tratamentos {

    private final int minimoLeiturasPorHora;
    private final int horasSensorTravado;
    private final int minutosFalhaComunicacao;
    private final int minutosBombaDesligada;

    /**
     * @param minimoLeiturasPorHora   leituras mínimas (de 60) para a hora contar. Abaixo disso é "Sem dados".
     *                                Também é o mínimo de leituras com a bomba ligada para a hora ser "Operando".
     * @param horasSensorTravado      horas com o mesmo valor repetido (bomba ligada) para o sensor ser considerado travado
     * @param minutosFalhaComunicacao buraco entre duas linhas a partir do qual se registra falha de comunicação
     * @param minutosBombaDesligada   tempo mínimo com rotação zero para registrar uma parada
     */
    public Tratamentos(int minimoLeiturasPorHora, int horasSensorTravado, int minutosFalhaComunicacao,
                       int minutosBombaDesligada) {
        this.minimoLeiturasPorHora = minimoLeiturasPorHora;
        this.horasSensorTravado = horasSensorTravado;
        this.minutosFalhaComunicacao = minutosFalhaComunicacao;
        this.minutosBombaDesligada = minutosBombaDesligada;
    }

    /** Todas as ocorrências do período: sensores travados, falhas de comunicação e paradas. */
    public List<Ocorrencia> ocorrencias(List<Leitura> leituras) {
        List<Ocorrencia> todas = new ArrayList<>();
        todas.addAll(sensoresTravados(leituras));
        todas.addAll(falhasDeComunicacao(leituras));
        todas.addAll(paradas(leituras));
        return todas;
    }

    // ===================== Janela de 1 hora =====================

    /**
     * Junta as leituras de minuto em horas e calcula a média de cada sinal.
     * - menos de minimoLeiturasPorHora leituras → SEM_DADOS (inclusive horas sem nenhuma linha);
     * - menos de minimoLeiturasPorHora leituras com a bomba ligada → DESLIGADA;
     * - senão → OPERANDO, com a média só das leituras com a bomba ligada.
     *
     * @param ocorrencias as ocorrências do período (as de sensor travado tiram o sinal das regras)
     */
    public List<HoraAnalisada> agruparPorHora(List<Leitura> leituras, List<Ocorrencia> ocorrencias) {
        List<HoraAnalisada> horas = new ArrayList<>();
        if (leituras.isEmpty()) {
            return horas;
        }
        // 1. separa as leituras por hora
        Map<LocalDateTime, List<Leitura>> porHora = new HashMap<>();
        for (Leitura leitura : leituras) {
            LocalDateTime hora = inicioDaHora(leitura.getDataHora());
            if (!porHora.containsKey(hora)) {
                porHora.put(hora, new ArrayList<>());
            }
            porHora.get(hora).add(leitura);
        }

        // 2. passa hora por hora, da primeira à última (inclusive as horas sem nenhuma leitura)
        LocalDateTime hora = inicioDaHora(leituras.get(0).getDataHora());
        LocalDateTime ultima = inicioDaHora(leituras.get(leituras.size() - 1).getDataHora());
        while (!hora.isAfter(ultima)) {
            List<Leitura> daHora = porHora.getOrDefault(hora, new ArrayList<>());
            List<Leitura> ligadas = new ArrayList<>();
            for (Leitura leitura : daHora) {
                if (leitura.isBombaLigada()) {
                    ligadas.add(leitura);
                }
            }

            HoraAnalisada.Status status;
            if (daHora.size() < minimoLeiturasPorHora) {
                status = HoraAnalisada.Status.SEM_DADOS;
            } else if (ligadas.size() < minimoLeiturasPorHora) {
                status = HoraAnalisada.Status.DESLIGADA;
            } else {
                status = HoraAnalisada.Status.OPERANDO;
            }

            Map<Sinal, Double> medias = new HashMap<>();
            if (status == HoraAnalisada.Status.OPERANDO) {
                medias = medias(ligadas);
            }
            horas.add(new HoraAnalisada(hora, status, daHora.size(), ligadas.size(), medias,
                    sinaisTravados(hora, ocorrencias)));
            hora = hora.plusHours(1);
        }
        return horas;
    }

    private Map<Sinal, Double> medias(List<Leitura> leituras) {
        Map<Sinal, Double> medias = new HashMap<>();
        for (Sinal sinal : Sinal.values()) {
            double soma = 0;
            int quantidade = 0;
            for (Leitura leitura : leituras) {
                Double valor = leitura.getValor(sinal);
                if (valor != null) {
                    soma = soma + valor;
                    quantidade++;
                }
            }
            if (quantidade > 0) {
                medias.put(sinal, soma / quantidade);
            }
        }
        return medias;
    }

    /** Sinais travados em algum momento desta hora. */
    private List<Sinal> sinaisTravados(LocalDateTime inicioHora, List<Ocorrencia> ocorrencias) {
        List<Sinal> travados = new ArrayList<>();
        LocalDateTime fimHora = inicioHora.plusHours(1);
        for (Ocorrencia ocorrencia : ocorrencias) {
            boolean ehSensorTravado = ocorrencia.getTipo() == Ocorrencia.Tipo.SENSOR_TRAVADO;
            boolean pegaEstaHora = ocorrencia.getInicio().isBefore(fimHora) && !ocorrencia.getFim().isBefore(inicioHora);
            if (ehSensorTravado && pegaEstaHora && !travados.contains(ocorrencia.getSinal())) {
                travados.add(ocorrencia.getSinal());
            }
        }
        return travados;
    }

    private static LocalDateTime inicioDaHora(LocalDateTime momento) {
        return momento.truncatedTo(ChronoUnit.HOURS);
    }

    // ===================== Sensor travado =====================

    /**
     * Um sensor de verdade sempre oscila um pouco. Se o valor fica idêntico por
     * horasSensorTravado horas com a bomba girando, o problema é o sensor.
     * Só contam leituras com a bomba ligada (parada, vários sinais ficam em zero de propósito).
     * Um buraco de comunicação interrompe a contagem.
     */
    public List<Ocorrencia> sensoresTravados(List<Leitura> leituras) {
        List<Ocorrencia> ocorrencias = new ArrayList<>();
        for (Sinal sinal : Sinal.values()) {
            if (sinal == Sinal.ROTACAO) {
                continue;
            }
            Double valorRepetido = null;
            LocalDateTime inicio = null;
            LocalDateTime ultima = null;
            int quantidade = 0;
            for (Leitura leitura : leituras) {
                Double valor = leitura.getValor(sinal);
                if (!leitura.isBombaLigada() || valor == null) {
                    continue;
                }
                boolean buraco = ultima != null
                        && Duration.between(ultima, leitura.getDataHora()).toMinutes() > minutosFalhaComunicacao;
                if (valor.equals(valorRepetido) && !buraco) {
                    ultima = leitura.getDataHora();
                    quantidade++;
                } else {
                    registrarSeTravado(sinal, valorRepetido, inicio, ultima, quantidade, ocorrencias);
                    valorRepetido = valor;
                    inicio = leitura.getDataHora();
                    ultima = leitura.getDataHora();
                    quantidade = 1;
                }
            }
            registrarSeTravado(sinal, valorRepetido, inicio, ultima, quantidade, ocorrencias);
        }
        return ocorrencias;
    }

    private void registrarSeTravado(Sinal sinal, Double valor, LocalDateTime inicio, LocalDateTime fim,
                                    int quantidade, List<Ocorrencia> ocorrencias) {
        if (valor == null) {
            return;
        }
        Duration duracao = Duration.between(inicio, fim);
        if (duracao.toMinutes() < horasSensorTravado * 60L) {
            return;
        }
        String descricao = String.format(Locale.forLanguageTag("pt-BR"),
                "%s repetiu %.2f %s por %dh%02d (%d leituras). Sinal fora das regras neste período.",
                sinal.nome(), valor, sinal.unidade(), duracao.toHours(), duracao.toMinutesPart(), quantidade);
        ocorrencias.add(new Ocorrencia(Ocorrencia.Tipo.SENSOR_TRAVADO, sinal, inicio, fim, descricao));
    }

    // ===================== Falha de comunicação =====================

    /**
     * A bomba manda uma linha por minuto. Se passam mais de minutosFalhaComunicacao minutos
     * entre duas linhas, o buraco é registrado. Nenhum valor é inventado para preenchê-lo.
     */
    public List<Ocorrencia> falhasDeComunicacao(List<Leitura> leituras) {
        List<Ocorrencia> ocorrencias = new ArrayList<>();
        for (int i = 1; i < leituras.size(); i++) {
            LocalDateTime anterior = leituras.get(i - 1).getDataHora();
            LocalDateTime atual = leituras.get(i).getDataHora();
            long minutos = Duration.between(anterior, atual).toMinutes();
            if (minutos > minutosFalhaComunicacao) {
                ocorrencias.add(new Ocorrencia(Ocorrencia.Tipo.FALHA_COMUNICACAO, null, anterior.plusMinutes(1),
                        atual.minusMinutes(1), (minutos - 1) + " minutos sem nenhuma leitura."));
            }
        }
        return ocorrencias;
    }

    // ===================== Bomba desligada =====================

    /** Registra os períodos com rotação zero. Bomba parada de propósito não é falha. */
    public List<Ocorrencia> paradas(List<Leitura> leituras) {
        List<Ocorrencia> ocorrencias = new ArrayList<>();
        LocalDateTime inicio = null;
        LocalDateTime fim = null;
        for (Leitura leitura : leituras) {
            if (!leitura.isBombaLigada()) {
                if (inicio == null) {
                    inicio = leitura.getDataHora();
                }
                fim = leitura.getDataHora();
            } else if (inicio != null) {
                registrarParada(inicio, fim, ocorrencias);
                inicio = null;
            }
        }
        if (inicio != null) {
            registrarParada(inicio, fim, ocorrencias);
        }
        return ocorrencias;
    }

    private void registrarParada(LocalDateTime inicio, LocalDateTime fim, List<Ocorrencia> ocorrencias) {
        long minutos = Duration.between(inicio, fim).toMinutes() + 1;
        if (minutos >= minutosBombaDesligada) {
            ocorrencias.add(new Ocorrencia(Ocorrencia.Tipo.BOMBA_DESLIGADA, null, inicio, fim,
                    "Bomba parada por " + minutos + " minutos."));
        }
    }
}
