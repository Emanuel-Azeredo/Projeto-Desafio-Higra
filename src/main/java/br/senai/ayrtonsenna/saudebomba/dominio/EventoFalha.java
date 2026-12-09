package br.senai.ayrtonsenna.saudebomba.dominio;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Falha real registrada pela HIGRA (aba "Eventos" da planilha).
 *
 * Serve só para medir se o sistema avisou antes do alarme: as regras nunca leem os eventos.
 */
public class EventoFalha {

    private final String maquina;
    private final String codigo;
    private final String tipo;
    private final LocalDateTime inicio;
    private final LocalDateTime fim;
    private final LocalDateTime alarme;

    // ----- preenchido pelo método confrontar -----
    private Alerta primeiroAviso;
    private Long antecedenciaMinutos;

    public EventoFalha(String maquina, String codigo, String tipo, LocalDateTime inicio, LocalDateTime fim,
                       LocalDateTime alarme) {
        this.maquina = maquina;
        this.codigo = codigo;
        this.tipo = tipo;
        this.inicio = inicio;
        this.fim = fim;
        this.alarme = alarme;
    }

    /** Diz se um momento está dentro do período do evento (início e fim incluídos). */
    public boolean contem(LocalDateTime momento) {
        return !momento.isBefore(inicio) && !momento.isAfter(fim);
    }

    /**
     * Procura o primeiro alerta que disparou entre o início do evento e o alarme da HIGRA.
     * Se achar, o evento foi "pego antes do alarme" e a antecedência é o tempo até o alarme.
     *
     * Alertas que já estavam ativos antes do evento começar não contam, porque vieram de outra coisa.
     *
     * @param alertas alertas em ordem de disparo
     */
    public void confrontar(List<Alerta> alertas) {
        primeiroAviso = null;
        antecedenciaMinutos = null;
        for (Alerta alerta : alertas) {
            boolean depoisDoInicio = !alerta.getDisparo().isBefore(inicio);
            boolean antesDoAlarme = alerta.getDisparo().isBefore(alarme);
            if (depoisDoInicio && antesDoAlarme) {
                primeiroAviso = alerta;
                antecedenciaMinutos = Duration.between(alerta.getDisparo(), alarme).toMinutes();
                return;
            }
        }
    }

    public boolean isPegoAntesDoAlarme() {
        return primeiroAviso != null;
    }

    public String getMaquina() {
        return maquina;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getTipo() {
        return tipo;
    }

    public LocalDateTime getInicio() {
        return inicio;
    }

    public LocalDateTime getFim() {
        return fim;
    }

    public LocalDateTime getAlarme() {
        return alarme;
    }

    public Alerta getPrimeiroAviso() {
        return primeiroAviso;
    }

    public Long getAntecedenciaMinutos() {
        return antecedenciaMinutos;
    }
}
