package br.senai.ayrtonsenna.saudebomba.regras;

import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;

import java.util.List;

/**
 * R3 – Funcionamento abaixo do normal.
 * SE corrente < 300 A OU vazão < 200 m³/h, POR 2 horas seguidas, ENTÃO tira 15 pontos.
 */
public class RegraAbaixoDoNormal extends Regra {

    private final double correnteMin;
    private final double vazaoMin;

    public RegraAbaixoDoNormal(double correnteMin, double vazaoMin, int persistenciaHoras, int desconto,
                               int recuperacaoHoras) {
        super("R3", "Funcionamento abaixo do normal", true, desconto, persistenciaHoras, recuperacaoHoras,
                "Bomba está com funcionamento abaixo do normal. É necessário verificar a bomba e realizar uma intervenção.",
                "Corrente < " + numero(correnteMin) + " A OU vazão < " + numero(vazaoMin) + " m³/h",
                List.of(Sinal.CORRENTE_MEDIA, Sinal.VAZAO));
        this.correnteMin = correnteMin;
        this.vazaoMin = vazaoMin;
    }

    @Override
    public Resultado avaliar(HoraAnalisada hora) {
        Double corrente = hora.mediaConfiavel(Sinal.CORRENTE_MEDIA);
        Double vazao = hora.mediaConfiavel(Sinal.VAZAO);
        if (corrente != null && corrente < correnteMin) {
            return Resultado.SIM;
        }
        if (vazao != null && vazao < vazaoMin) {
            return Resultado.SIM;
        }
        if (corrente == null || vazao == null) {
            return Resultado.SEM_DADO;
        }
        return Resultado.NAO;
    }
}
