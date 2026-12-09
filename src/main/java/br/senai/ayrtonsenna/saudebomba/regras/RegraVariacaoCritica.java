package br.senai.ayrtonsenna.saudebomba.regras;

import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;

import java.util.List;

/**
 * R4 – Variação crítica.
 * SE corrente > 408 A OU corrente < 294 A OU vazão > 234,6 m³/h OU vazão < 196 m³/h,
 * POR 1 hora, ENTÃO tira 10 pontos.
 */
public class RegraVariacaoCritica extends Regra {

    private final double correnteMin;
    private final double correnteMax;
    private final double vazaoMin;
    private final double vazaoMax;

    public RegraVariacaoCritica(double correnteMin, double correnteMax, double vazaoMin, double vazaoMax,
                                int persistenciaHoras, int desconto, int recuperacaoHoras) {
        super("R4", "Variação crítica", true, desconto, persistenciaHoras, recuperacaoHoras,
                "Houve uma variação além do limite normal. Verificar a bomba e os sensores.",
                "Corrente > " + numero(correnteMax) + " A ou < " + numero(correnteMin) + " A OU vazão > "
                        + numero(vazaoMax) + " m³/h ou < " + numero(vazaoMin) + " m³/h",
                List.of(Sinal.CORRENTE_MEDIA, Sinal.VAZAO));
        this.correnteMin = correnteMin;
        this.correnteMax = correnteMax;
        this.vazaoMin = vazaoMin;
        this.vazaoMax = vazaoMax;
    }

    @Override
    public Resultado avaliar(HoraAnalisada hora) {
        Double corrente = hora.mediaConfiavel(Sinal.CORRENTE_MEDIA);
        Double vazao = hora.mediaConfiavel(Sinal.VAZAO);
        if (corrente != null && (corrente > correnteMax || corrente < correnteMin)) {
            return Resultado.SIM;
        }
        if (vazao != null && (vazao > vazaoMax || vazao < vazaoMin)) {
            return Resultado.SIM;
        }
        if (corrente == null || vazao == null) {
            return Resultado.SEM_DADO;
        }
        return Resultado.NAO;
    }
}
