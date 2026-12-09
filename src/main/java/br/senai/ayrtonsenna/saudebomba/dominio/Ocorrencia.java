package br.senai.ayrtonsenna.saudebomba.dominio;

import java.time.LocalDateTime;

/** Situação que não é falha da bomba, mas precisa ficar registrada. */
public class Ocorrencia {

    public enum Tipo {
        SENSOR_TRAVADO,
        FALHA_COMUNICACAO,
        BOMBA_DESLIGADA
    }

    private final Tipo tipo;
    private final Sinal sinal;
    private final LocalDateTime inicio;
    private final LocalDateTime fim;
    private final String descricao;

    /** @param sinal sinal afetado (só no sensor travado; nos outros tipos é null) */
    public Ocorrencia(Tipo tipo, Sinal sinal, LocalDateTime inicio, LocalDateTime fim, String descricao) {
        this.tipo = tipo;
        this.sinal = sinal;
        this.inicio = inicio;
        this.fim = fim;
        this.descricao = descricao;
    }

    public Tipo getTipo() {
        return tipo;
    }

    public Sinal getSinal() {
        return sinal;
    }

    public LocalDateTime getInicio() {
        return inicio;
    }

    public LocalDateTime getFim() {
        return fim;
    }

    public String getDescricao() {
        return descricao;
    }
}
