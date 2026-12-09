package br.senai.ayrtonsenna.saudebomba.dominio;

import br.senai.ayrtonsenna.saudebomba.regras.EstadoRegra;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Uma hora de funcionamento: é a "janela de tempo" que as regras olham.
 *
 * Ela é criada pelos Tratamentos (com as médias da hora) e depois completada
 * pelo MotorDeRegras (com o estado de cada regra, a nota e a mensagem).
 */
public class HoraAnalisada {

    /** Situação da hora antes de aplicar as regras. */
    public enum Status {
        OPERANDO,   // bomba ligada na maior parte da hora: as regras rodam
        DESLIGADA,  // bomba parada (rotação zero): nenhuma regra roda
        SEM_DADOS   // faltaram leituras (falha de comunicação): não conta como normal
    }

    // ----- preenchido pelos Tratamentos -----
    private final LocalDateTime inicio;
    private final Status status;
    private final int totalLeituras;
    private final int leiturasOperando;
    private final Map<Sinal, Double> medias;
    private final List<Sinal> sinaisNaoConfiaveis;

    // ----- preenchido pelo MotorDeRegras -----
    private final List<EstadoRegra> regras = new ArrayList<>();
    private final List<String> regrasAtivas = new ArrayList<>();
    private Integer nota;
    private String mensagem;

    /**
     * @param medias              média de cada sinal, só com as leituras em que a bomba estava ligada
     * @param sinaisNaoConfiaveis sinais com sensor travado nesta hora (as regras não usam)
     */
    public HoraAnalisada(LocalDateTime inicio, Status status, int totalLeituras, int leiturasOperando,
                         Map<Sinal, Double> medias, List<Sinal> sinaisNaoConfiaveis) {
        this.inicio = inicio;
        this.status = status;
        this.totalLeituras = totalLeituras;
        this.leiturasOperando = leiturasOperando;
        this.medias = new HashMap<>(medias);
        this.sinaisNaoConfiaveis = new ArrayList<>(sinaisNaoConfiaveis);
    }

    /**
     * Média do sinal que as regras podem usar.
     *
     * @return a média, ou null se não houver dado ou se o sensor estiver travado
     */
    public Double mediaConfiavel(Sinal sinal) {
        if (sinaisNaoConfiaveis.contains(sinal)) {
            return null;
        }
        return medias.get(sinal);
    }

    public boolean isOperando() {
        return status == Status.OPERANDO;
    }

    /** Quando a hora fecha. É nesse momento que a média fica pronta e um aviso pode sair. */
    public LocalDateTime getFim() {
        return inicio.plusHours(1);
    }

    // ----- usados pelo MotorDeRegras -----

    public void adicionarEstado(EstadoRegra estado) {
        regras.add(estado);
    }

    public void adicionarRegraAtiva(String codigo) {
        regrasAtivas.add(codigo);
    }

    public void definirNota(Integer nota, String mensagem) {
        this.nota = nota;
        this.mensagem = mensagem;
    }

    // ----- getters -----

    public LocalDateTime getInicio() {
        return inicio;
    }

    public Status getStatus() {
        return status;
    }

    public int getTotalLeituras() {
        return totalLeituras;
    }

    public int getLeiturasOperando() {
        return leiturasOperando;
    }

    public Map<Sinal, Double> getMedias() {
        return medias;
    }

    public List<Sinal> getSinaisNaoConfiaveis() {
        return sinaisNaoConfiaveis;
    }

    public List<EstadoRegra> getRegras() {
        return regras;
    }

    public List<String> getRegrasAtivas() {
        return regrasAtivas;
    }

    /** Nota de 0 a 100, ou null quando a bomba não operou na hora. */
    public Integer getNota() {
        return nota;
    }

    public String getMensagem() {
        return mensagem;
    }
}
