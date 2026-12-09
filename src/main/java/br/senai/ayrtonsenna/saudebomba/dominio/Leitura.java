package br.senai.ayrtonsenna.saudebomba.dominio;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Uma linha da planilha: tudo o que a bomba mandou num minuto.
 *
 * Os atributos são final: depois de criada, a leitura não muda.
 * Assim nenhuma regra consegue alterar o dado original.
 */
public class Leitura {

    private final String maquina;
    private final LocalDateTime dataHora;
    private final Map<Sinal, Double> valores;
    private final boolean alarme;

    /**
     * @param valores valor de cada sinal neste minuto (sinais sem valor ficam de fora)
     * @param alarme  coluna "Alarme" da HIGRA (o alarme de limite fixo). As regras não usam.
     */
    public Leitura(String maquina, LocalDateTime dataHora, Map<Sinal, Double> valores, boolean alarme) {
        if (maquina == null || dataHora == null) {
            throw new IllegalArgumentException("Máquina e data/hora são obrigatórias");
        }
        this.maquina = maquina;
        this.dataHora = dataHora;
        this.alarme = alarme;
        this.valores = new HashMap<>();
        for (Sinal sinal : valores.keySet()) {
            Double valor = valores.get(sinal);
            if (valor != null && !valor.isNaN()) {
                this.valores.put(sinal, valor);
            }
        }
    }

    public String getMaquina() {
        return maquina;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    /** Valor do sinal, ou null se a planilha não trouxe. */
    public Double getValor(Sinal sinal) {
        return valores.get(sinal);
    }

    public boolean isAlarme() {
        return alarme;
    }

    /** A bomba está ligada quando a rotação é maior que zero. */
    public boolean isBombaLigada() {
        Double rotacao = valores.get(Sinal.ROTACAO);
        return rotacao != null && rotacao > 0;
    }
}
