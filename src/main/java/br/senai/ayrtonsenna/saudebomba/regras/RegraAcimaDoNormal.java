package br.senai.ayrtonsenna.saudebomba.regras;

import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;

import java.util.List;

/**
 * R2 – Funcionamento acima do normal.
 * SE corrente > 400 A OU vazão > 230 m³/h, POR 2 horas seguidas, ENTÃO tira 15 pontos.
 */
public class RegraAcimaDoNormal extends Regra {

    private final double correnteMax;
    private final double vazaoMax;

    public RegraAcimaDoNormal(double correnteMax, double vazaoMax, int persistenciaHoras, int desconto,
                              int recuperacaoHoras) {
        super("R2", "Funcionamento acima do normal", true, desconto, persistenciaHoras, recuperacaoHoras,
                "Bomba está com funcionamento acima do normal. É necessário verificar a bomba e realizar uma intervenção.",
                "Corrente > " + numero(correnteMax) + " A OU vazão > " + numero(vazaoMax) + " m³/h",
                List.of(Sinal.CORRENTE_MEDIA, Sinal.VAZAO));
        this.correnteMax = correnteMax;
        this.vazaoMax = vazaoMax;
    }

    @Override
    public Resultado avaliar(HoraAnalisada hora) {
        Double corrente = hora.mediaConfiavel(Sinal.CORRENTE_MEDIA);
        Double vazao = hora.mediaConfiavel(Sinal.VAZAO);
        if (corrente != null && corrente > correnteMax) {
            return Resultado.SIM;
        }
        if (vazao != null && vazao > vazaoMax) {
            return Resultado.SIM;
        }
        if (corrente == null || vazao == null) {
            return Resultado.SEM_DADO;
        }
        return Resultado.NAO;
    }
}
