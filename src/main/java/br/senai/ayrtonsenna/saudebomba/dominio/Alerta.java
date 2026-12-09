package br.senai.ayrtonsenna.saudebomba.dominio;

import java.time.LocalDateTime;
import java.util.List;

/** Um aviso gerado por uma regra, com o momento em que disparou e em que encerrou. */
public class Alerta {

    private final String maquina;
    private final String codigoRegra;
    private final String nomeRegra;
    private final int desconto;
    private final String mensagem;
    private final LocalDateTime inicioCondicao;
    private final LocalDateTime disparo;
    private final String motivo;
    private LocalDateTime encerramento;

    /**
     * @param inicioCondicao início da primeira hora em que a condição apareceu
     * @param disparo        quando o aviso saiu (fim da hora que completou a persistência)
     * @param encerramento   quando o aviso encerrou, ou null se continua ativo
     * @param motivo         valores que fizeram a regra disparar
     */
    public Alerta(String maquina, String codigoRegra, String nomeRegra, int desconto, String mensagem,
                  LocalDateTime inicioCondicao, LocalDateTime disparo, LocalDateTime encerramento, String motivo) {
        this.maquina = maquina;
        this.codigoRegra = codigoRegra;
        this.nomeRegra = nomeRegra;
        this.desconto = desconto;
        this.mensagem = mensagem;
        this.inicioCondicao = inicioCondicao;
        this.disparo = disparo;
        this.encerramento = encerramento;
        this.motivo = motivo;
    }

    /** Encerra o alerta (chamado pelo motor depois da recuperação). */
    public void encerrar(LocalDateTime momento) {
        this.encerramento = momento;
    }

    /** Aviso falso: disparou fora do período de todos os eventos reais. */
    public boolean isFalso(List<EventoFalha> eventos) {
        for (EventoFalha evento : eventos) {
            if (evento.contem(disparo)) {
                return false;
            }
        }
        return true;
    }

    public boolean isAtivo() {
        return encerramento == null;
    }

    public String getMaquina() {
        return maquina;
    }

    public String getCodigoRegra() {
        return codigoRegra;
    }

    public String getNomeRegra() {
        return nomeRegra;
    }

    public int getDesconto() {
        return desconto;
    }

    public String getMensagem() {
        return mensagem;
    }

    public LocalDateTime getInicioCondicao() {
        return inicioCondicao;
    }

    public LocalDateTime getDisparo() {
        return disparo;
    }

    public LocalDateTime getEncerramento() {
        return encerramento;
    }

    public String getMotivo() {
        return motivo;
    }
}
