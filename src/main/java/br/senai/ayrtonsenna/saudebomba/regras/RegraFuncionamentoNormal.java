package br.senai.ayrtonsenna.saudebomba.regras;

import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;

import java.util.List;

/**
 * R1 – Funcionamento normal.
 * SE corrente entre 300 e 400 A E vazão entre 200 e 230 m³/h, POR 1 hora,
 * ENTÃO informa que está tudo bem (sem desconto).
 */
public class RegraFuncionamentoNormal extends Regra {

    private final double correnteMin;
    private final double correnteMax;
    private final double vazaoMin;
    private final double vazaoMax;

    public RegraFuncionamentoNormal(double correnteMin, double correnteMax, double vazaoMin, double vazaoMax,
                                    int persistenciaHoras) {
        super("R1", "Funcionamento normal", false, 0, persistenciaHoras, 0,
                "Bomba em seu funcionamento normal, vazão e corrente não excedem o limite.",
                "Corrente entre " + numero(correnteMin) + " e " + numero(correnteMax) + " A E vazão entre "
                        + numero(vazaoMin) + " e " + numero(vazaoMax) + " m³/h",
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
        if (corrente == null || vazao == null) {
            return Resultado.SEM_DADO;
        }
        boolean correnteNormal = corrente >= correnteMin && corrente <= correnteMax;
        boolean vazaoNormal = vazao >= vazaoMin && vazao <= vazaoMax;
        if (correnteNormal && vazaoNormal) {
            return Resultado.SIM;
        }
        return Resultado.NAO;
    }
}
