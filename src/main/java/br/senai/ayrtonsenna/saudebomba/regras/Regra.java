package br.senai.ayrtonsenna.saudebomba.regras;

import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;

import java.util.List;
import java.util.Locale;

/**
 * Classe mãe de todas as regras. Uma regra segue o formato do template:
 * SE (condição) POR (persistência) ENTÃO (desconto e mensagem).
 *
 * Cada regra da turma é uma classe filha que só escreve o método {@link #avaliar}.
 * O MotorDeRegras só conhece esta classe mãe: para criar uma regra nova,
 * basta escrever uma classe filha nova, sem mexer no motor.
 */
public abstract class Regra {

    /** Resposta da condição numa hora. SEM_DADO = sensor travado, sinal ausente ou bomba parada. */
    public enum Resultado {
        SIM,
        NAO,
        SEM_DADO
    }

    private final String codigo;
    private final String nome;
    private final boolean alerta;
    private final int desconto;
    private final int persistenciaHoras;
    private final int recuperacaoHoras;
    private final String mensagem;
    private final String condicao;
    private final List<Sinal> sinais;

    /**
     * @param alerta            true se a regra gera alerta e tira pontos; false para a R1 (só confirma o normal)
     * @param persistenciaHoras horas seguidas com a condição verdadeira para a regra disparar
     * @param recuperacaoHoras  horas seguidas com a condição falsa para o alerta encerrar
     * @param condicao          texto da condição para a tabela de regras
     * @param sinais            sinais que a regra usa
     */
    protected Regra(String codigo, String nome, boolean alerta, int desconto, int persistenciaHoras,
                    int recuperacaoHoras, String mensagem, String condicao, List<Sinal> sinais) {
        if (desconto < 0 || persistenciaHoras < 1 || recuperacaoHoras < 0) {
            throw new IllegalArgumentException("Números inválidos na regra " + codigo);
        }
        this.codigo = codigo;
        this.nome = nome;
        this.alerta = alerta;
        this.desconto = desconto;
        this.persistenciaHoras = persistenciaHoras;
        this.recuperacaoHoras = recuperacaoHoras;
        this.mensagem = mensagem;
        this.condicao = condicao;
        this.sinais = sinais;
    }

    /** A parte "SE ...": olha as médias da hora e responde SIM, NAO ou SEM_DADO. */
    public abstract Resultado avaliar(HoraAnalisada hora);

    /** Valores que a regra olhou nesta hora, em texto. Ex.: "Corrente média 453,2 A · Vazão 237,8 m³/h". */
    public String descreverValores(HoraAnalisada hora) {
        String texto = "";
        for (Sinal sinal : sinais) {
            if (!texto.isEmpty()) {
                texto = texto + " · ";
            }
            Double valor = hora.mediaConfiavel(sinal);
            texto = texto + sinal.nome() + " " + (valor == null ? "sem dado" : numero(valor) + " " + sinal.unidade());
        }
        return texto;
    }

    /** Formata número no padrão brasileiro: 412.34 → "412,3"; 400.0 → "400". */
    protected static String numero(double valor) {
        if (valor == Math.rint(valor)) {
            return String.format(Locale.forLanguageTag("pt-BR"), "%.0f", valor);
        }
        return String.format(Locale.forLanguageTag("pt-BR"), "%.1f", valor);
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNome() {
        return nome;
    }

    public boolean isAlerta() {
        return alerta;
    }

    public int getDesconto() {
        return desconto;
    }

    public int getPersistenciaHoras() {
        return persistenciaHoras;
    }

    public int getRecuperacaoHoras() {
        return recuperacaoHoras;
    }

    public String getMensagem() {
        return mensagem;
    }

    public String getCondicao() {
        return condicao;
    }

    public List<Sinal> getSinais() {
        return sinais;
    }
}
