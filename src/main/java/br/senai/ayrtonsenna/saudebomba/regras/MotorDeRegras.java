package br.senai.ayrtonsenna.saudebomba.regras;

import br.senai.ayrtonsenna.saudebomba.dominio.Alerta;
import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Aplica as regras hora a hora e calcula a nota de saúde.
 *
 * Funciona como se o sistema estivesse rodando ao vivo: em cada hora,
 * o motor só conhece aquela hora e as anteriores. Para cada regra ele conta:
 *
 * - PERSISTÊNCIA: horas seguidas com a condição verdadeira.
 *   Ao chegar no mínimo da regra, ela dispara (e gera um alerta).
 * - RECUPERAÇÃO: depois de disparar, horas seguidas com a condição falsa.
 *   Ao chegar no mínimo, o alerta encerra.
 *
 * Horas com a bomba desligada, sem dados ou com sensor travado não contam
 * nem a favor nem contra: os contadores ficam parados.
 */
public class MotorDeRegras {

    public static final int NOTA_INICIAL = 100;

    private final List<Regra> regras;

    public MotorDeRegras(List<Regra> regras) {
        if (regras.isEmpty()) {
            throw new IllegalArgumentException("Informe pelo menos uma regra");
        }
        this.regras = regras;
    }

    /**
     * Passa por todas as horas, em ordem. Em cada hora, preenche o estado de cada regra,
     * a nota e a mensagem.
     *
     * @return os alertas gerados no período
     */
    public List<Alerta> aplicar(String maquina, List<HoraAnalisada> horas) {
        int quantidade = regras.size();

        // A "memória" de cada regra entre uma hora e a próxima (posição i = regra i).
        int[] horasSeguidas = new int[quantidade];
        int[] horasRecuperacao = new int[quantidade];
        boolean[] ativa = new boolean[quantidade];
        LocalDateTime[] inicioDaCondicao = new LocalDateTime[quantidade];
        Alerta[] alertaAberto = new Alerta[quantidade];

        List<Alerta> alertas = new ArrayList<>();

        for (HoraAnalisada hora : horas) {
            for (int i = 0; i < quantidade; i++) {
                Regra regra = regras.get(i);

                Regra.Resultado resultado = Regra.Resultado.SEM_DADO;
                if (hora.isOperando()) {
                    resultado = regra.avaliar(hora);
                }

                if (resultado == Regra.Resultado.SIM) {
                    // condição verdadeira: conta mais uma hora de persistência
                    if (horasSeguidas[i] == 0) {
                        inicioDaCondicao[i] = hora.getInicio();
                    }
                    horasSeguidas[i]++;
                    horasRecuperacao[i] = 0;
                    if (!ativa[i] && horasSeguidas[i] >= regra.getPersistenciaHoras()) {
                        ativa[i] = true;
                        if (regra.isAlerta()) {
                            alertaAberto[i] = new Alerta(maquina, regra.getCodigo(), regra.getNome(),
                                    regra.getDesconto(), regra.getMensagem(), inicioDaCondicao[i], hora.getFim(),
                                    null, regra.descreverValores(hora));
                            alertas.add(alertaAberto[i]);
                        }
                    }
                } else if (resultado == Regra.Resultado.NAO) {
                    // condição falsa: zera a persistência e, se estava ativa, conta a recuperação
                    horasSeguidas[i] = 0;
                    if (ativa[i]) {
                        horasRecuperacao[i]++;
                        if (horasRecuperacao[i] >= regra.getRecuperacaoHoras()) {
                            ativa[i] = false;
                            horasRecuperacao[i] = 0;
                            if (alertaAberto[i] != null) {
                                alertaAberto[i].encerrar(hora.getFim());
                                alertaAberto[i] = null;
                            }
                        }
                    }
                }
                // SEM_DADO: nada muda

                String motivo = hora.isOperando() ? regra.descreverValores(hora) : "Regra não aplicada nesta hora";
                hora.adicionarEstado(new EstadoRegra(regra.getCodigo(), resultado, horasSeguidas[i],
                        horasRecuperacao[i], ativa[i], motivo));
            }
            calcularNota(hora, ativa);
        }
        return alertas;
    }

    /**
     * Nota = 100 − (desconto de cada regra de alerta ativa), nunca menos que 0.
     * Com as regras da turma: 100 − 15 (R2) − 15 (R3) − 10 (R4).
     */
    private void calcularNota(HoraAnalisada hora, boolean[] ativa) {
        if (hora.getStatus() == HoraAnalisada.Status.DESLIGADA) {
            hora.definirNota(null, "Bomba desligada. As regras não rodam nesta hora.");
            return;
        }
        if (hora.getStatus() == HoraAnalisada.Status.SEM_DADOS) {
            hora.definirNota(null, "Sem dados nesta hora (falha de comunicação). Não conta como funcionamento normal.");
            return;
        }

        int nota = NOTA_INICIAL;
        String mensagem = "";
        String mensagemNormal = null;
        for (int i = 0; i < regras.size(); i++) {
            Regra regra = regras.get(i);
            if (ativa[i] && regra.isAlerta()) {
                nota = nota - regra.getDesconto();
                hora.adicionarRegraAtiva(regra.getCodigo());
                if (!mensagem.isEmpty()) {
                    mensagem = mensagem + "\n";
                }
                mensagem = mensagem + regra.getCodigo() + ": " + regra.getMensagem();
            } else if (ativa[i]) {
                mensagemNormal = regra.getMensagem();
            }
        }
        if (nota < 0) {
            nota = 0;
        }
        if (mensagem.isEmpty()) {
            if (mensagemNormal != null) {
                mensagem = mensagemNormal;
            } else {
                mensagem = "Sinais fora da faixa normal, mas ainda sem a persistência necessária para gerar alerta.";
            }
        }
        hora.definirNota(nota, mensagem);
    }

    public List<Regra> getRegras() {
        return regras;
    }
}
