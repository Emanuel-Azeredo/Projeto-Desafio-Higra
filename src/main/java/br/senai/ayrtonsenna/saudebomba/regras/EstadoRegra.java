package br.senai.ayrtonsenna.saudebomba.regras;

/**
 * Como uma regra ficou no fim de uma hora. É o que a tela mostra em "Regras nesta hora".
 */
public class EstadoRegra {

    private final String codigo;
    private final Regra.Resultado resultado;
    private final int horasSeguidas;
    private final int horasRecuperacao;
    private final boolean ativa;
    private final String motivo;

    /**
     * @param resultado        resposta da condição nesta hora
     * @param horasSeguidas    há quantas horas seguidas a condição vale (persistência)
     * @param horasRecuperacao há quantas horas seguidas a condição deixou de valer, com o alerta ainda ativo
     * @param ativa            se a regra está ativa no fim da hora
     * @param motivo           valores que a regra olhou nesta hora
     */
    public EstadoRegra(String codigo, Regra.Resultado resultado, int horasSeguidas, int horasRecuperacao,
                       boolean ativa, String motivo) {
        this.codigo = codigo;
        this.resultado = resultado;
        this.horasSeguidas = horasSeguidas;
        this.horasRecuperacao = horasRecuperacao;
        this.ativa = ativa;
        this.motivo = motivo;
    }

    public String getCodigo() {
        return codigo;
    }

    public Regra.Resultado getResultado() {
        return resultado;
    }

    public int getHorasSeguidas() {
        return horasSeguidas;
    }

    public int getHorasRecuperacao() {
        return horasRecuperacao;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public String getMotivo() {
        return motivo;
    }
}
